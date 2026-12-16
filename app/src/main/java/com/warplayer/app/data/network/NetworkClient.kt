package com.warplayer.app.data.network

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.NetworkProtocol
import com.warplayer.app.data.local.db.NetworkServerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import java.util.EnumSet
import java.util.concurrent.TimeUnit

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val mediaType: MediaType? = null,
    val streamUri: String = ""
)

object MediaExtensionHelper {
    private val videoExts = setOf("mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "m4v", "ts", "3gp", "m3u8", "mpd")
    private val audioExts = setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "wma", "alac")

    fun detectMediaType(name: String): MediaType? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            ext in videoExts -> MediaType.VIDEO
            ext in audioExts -> MediaType.AUDIO
            else -> null
        }
    }

    fun toNetworkMediaItem(entry: RemoteEntry, server: NetworkServerEntity): MediaItemEntity {
        val type = entry.mediaType ?: MediaType.VIDEO
        return MediaItemEntity(
            id = "net_${server.id}_${entry.path.hashCode()}",
            title = entry.name.substringBeforeLast('.').ifBlank { entry.name },
            uri = entry.streamUri,
            filePath = entry.path,
            mimeType = if (type == MediaType.VIDEO) "video/*" else "audio/*",
            mediaType = type,
            sourceType = MediaSourceType.NETWORK,
            sizeBytes = entry.sizeBytes,
            folderName = server.name,
            folderPath = entry.path
        )
    }
}

class NetworkBrowser(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    suspend fun listDirectory(server: NetworkServerEntity, subPath: String = ""): Result<List<RemoteEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (server.protocol) {
                    NetworkProtocol.SMB -> listSmb(server, subPath)
                    NetworkProtocol.FTP -> listFtp(server, subPath)
                    NetworkProtocol.WEBDAV -> listWebDav(server, subPath)
                    NetworkProtocol.HTTP_STREAM -> {
                        val url = server.shareOrPath.ifBlank { server.host }
                        val detected = MediaExtensionHelper.detectMediaType(url) ?: MediaType.VIDEO
                        listOf(
                            RemoteEntry(
                                name = server.name,
                                path = url,
                                isDirectory = false,
                                mediaType = detected,
                                streamUri = url
                            )
                        )
                    }
                }
            }
        }

    private fun listSmb(server: NetworkServerEntity, subPath: String): List<RemoteEntry> {
        val client = SMBClient()
        return client.use { smb ->
            val port = if (server.port > 0) server.port else 445
            val connection = smb.connect(server.host, port)
            connection.use { conn ->
                val auth = if (server.username.isBlank()) {
                    AuthenticationContext.guest()
                } else {
                    AuthenticationContext(server.username, server.password.toCharArray(), "")
                }
                val session = conn.authenticate(auth)
                session.use { sess ->
                    val shareName = server.shareOrPath.trim('/', '\\')
                    val share = sess.connectShare(shareName) as DiskShare
                    share.use { disk ->
                        val normalized = subPath.trim('/', '\\').replace('/', '\\')
                        disk.list(normalized)
                            .filter { it.fileName != "." && it.fileName != ".." }
                            .mapNotNull { info ->
                                val isDir = (info.fileAttributes and 0x10L) != 0L
                                val mediaType = if (isDir) null else MediaExtensionHelper.detectMediaType(info.fileName)
                                if (!isDir && mediaType == null) return@mapNotNull null
                                val childPath = if (normalized.isEmpty()) info.fileName else "$normalized/${info.fileName}"
                                val uri = buildSmbUri(server, childPath)
                                RemoteEntry(
                                    name = info.fileName,
                                    path = childPath,
                                    isDirectory = isDir,
                                    sizeBytes = info.endOfFile,
                                    mediaType = mediaType,
                                    streamUri = uri
                                )
                            }
                            .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
                    }
                }
            }
        }
    }

    private fun listFtp(server: NetworkServerEntity, subPath: String): List<RemoteEntry> {
        val ftp = FTPClient()
        try {
            val port = if (server.port > 0) server.port else 21
            ftp.connectTimeout = 12_000
            ftp.connect(server.host, port)
            val user = server.username.ifBlank { "anonymous" }
            val pass = server.password.ifBlank { "anonymous@warplayer" }
            if (!ftp.login(user, pass)) error("FTP login failed")
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)

            val base = server.shareOrPath.trim('/')
            val rel = subPath.trim('/')
            val fullDir = listOf(base, rel).filter { it.isNotEmpty() }.joinToString("/", prefix = "/")

            return ftp.listFiles(fullDir)
                .filter { it.name != "." && it.name != ".." }
                .mapNotNull { file ->
                    val isDir = file.isDirectory
                    val mediaType = if (isDir) null else MediaExtensionHelper.detectMediaType(file.name)
                    if (!isDir && mediaType == null) return@mapNotNull null
                    val childRel = if (rel.isEmpty()) file.name else "$rel/${file.name}"
                    val childFull = if (fullDir == "/") "/${file.name}" else "$fullDir/${file.name}"
                    val uri = buildFtpUri(server, childFull)
                    RemoteEntry(
                        name = file.name,
                        path = childRel,
                        isDirectory = isDir,
                        sizeBytes = file.size,
                        mediaType = mediaType,
                        streamUri = uri
                    )
                }
                .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { ftp.logout() }
            runCatching { ftp.disconnect() }
        }
    }

    private fun listWebDav(server: NetworkServerEntity, subPath: String): List<RemoteEntry> {
        val baseUrl = buildWebDavBaseUrl(server)
        val targetUrl = if (subPath.isBlank()) baseUrl else "${baseUrl.trimEnd('/')}/${subPath.trimStart('/')}"
        val reqBuilder = Request.Builder()
            .url(targetUrl)
            .method("PROPFIND", "".toRequestBody("application/xml".toMediaType()))
            .header("Depth", "1")
        if (server.username.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(server.username, server.password))
        }
        val body = okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 207) {
                error("WebDAV PROPFIND failed: HTTP ${resp.code}")
            }
            resp.body?.string().orEmpty()
        }

        val hrefRegex = Regex("<(?:[a-zA-Z0-9_-]+:)?href[^>]*>([^<]+)</(?:[a-zA-Z0-9_-]+:)?href>", RegexOption.IGNORE_CASE)
        val basePath = Uri.parse(targetUrl).encodedPath.orEmpty().trimEnd('/')

        return hrefRegex.findAll(body)
            .map { it.groupValues[1].trim() }
            .mapNotNull { rawHref ->
                val decoded = runCatching { URLDecoder.decode(rawHref, "UTF-8") }.getOrDefault(rawHref)
                val hrefPath = Uri.parse(decoded).path ?: decoded
                val trimmed = hrefPath.trimEnd('/')
                if (trimmed == basePath || trimmed.isEmpty()) return@mapNotNull null
                val name = trimmed.substringAfterLast('/')
                if (name.isBlank()) return@mapNotNull null
                val isDir = rawHref.endsWith("/")
                val mediaType = if (isDir) null else MediaExtensionHelper.detectMediaType(name)
                if (!isDir && mediaType == null) return@mapNotNull null

                val childSub = if (subPath.isBlank()) name else "${subPath.trimEnd('/')}/$name"
                val streamUrl = if (rawHref.startsWith("http")) {
                    injectBasicAuthIfNeeded(rawHref, server)
                } else {
                    val schemeHost = "${Uri.parse(baseUrl).scheme}://${Uri.parse(baseUrl).encodedAuthority}"
                    injectBasicAuthIfNeeded("$schemeHost$rawHref", server)
                }

                RemoteEntry(
                    name = name,
                    path = childSub,
                    isDirectory = isDir,
                    mediaType = mediaType,
                    streamUri = streamUrl
                )
            }
            .distinctBy { it.path }
            .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            .toList()
    }

    private fun buildWebDavBaseUrl(server: NetworkServerEntity): String {
        val rawHost = server.host.trim().trimEnd('/')
        val withScheme = if (rawHost.startsWith("http://") || rawHost.startsWith("https://")) rawHost else "https://$rawHost"
        val withPort = if (server.port > 0 && !withScheme.substringAfter("://").contains(":")) {
            "$withScheme:${server.port}"
        } else withScheme
        val path = server.shareOrPath.trim('/')
        return if (path.isEmpty()) "$withPort/" else "$withPort/$path/"
    }

    private fun injectBasicAuthIfNeeded(url: String, server: NetworkServerEntity): String {
        if (server.username.isBlank()) return url
        val uri = Uri.parse(url)
        val userInfo = "${Uri.encode(server.username)}:${Uri.encode(server.password)}"
        return uri.buildUpon().encodedAuthority("$userInfo@${uri.encodedAuthority}").build().toString()
    }

    private fun buildSmbUri(server: NetworkServerEntity, filePath: String): String {
        val portPart = if (server.port > 0) ":${server.port}" else ""
        val authPart = if (server.username.isNotBlank()) {
            "${Uri.encode(server.username)}:${Uri.encode(server.password)}@"
        } else ""
        val share = Uri.encode(server.shareOrPath.trim('/', '\\'))
        val encodedPath = filePath.split('/', '\\').joinToString("/") { Uri.encode(it) }
        return "smb://$authPart${server.host}$portPart/$share/$encodedPath"
    }

    private fun buildFtpUri(server: NetworkServerEntity, fullPath: String): String {
        val portPart = if (server.port > 0) ":${server.port}" else ""
        val authPart = if (server.username.isNotBlank()) {
            "${Uri.encode(server.username)}:${Uri.encode(server.password)}@"
        } else ""
        val encodedPath = fullPath.trimStart('/').split('/').joinToString("/") { Uri.encode(it) }
        return "ftp://$authPart${server.host}$portPart/$encodedPath"
    }
}

/**
 * Custom Media3 DataSource.Factory that supports local files, content URIs, HTTP/HTTPS (with Basic Auth),
 * SMB shares (smb://), and FTP servers (ftp://).
 */
@OptIn(UnstableApi::class)
class WarPlayerDataSourceFactory(context: Context) : DataSource.Factory {
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val userInfo = req.url.encodedUsername.takeIf { it.isNotEmpty() }
            if (userInfo != null && req.header("Authorization") == null) {
                val cred = Credentials.basic(req.url.username, req.url.password)
                chain.proceed(req.newBuilder().header("Authorization", cred).build())
            } else {
                chain.proceed(req)
            }
        }
        .build()

    private val httpFactory = OkHttpDataSource.Factory(okHttpClient)
    private val defaultFactory = DefaultDataSource.Factory(context, httpFactory)

    override fun createDataSource(): DataSource = RoutingDataSource(defaultFactory.createDataSource())

    private class RoutingDataSource(
        private val delegateDefault: DataSource
    ) : DataSource {
        private var active: DataSource? = null
        private val listeners = mutableListOf<androidx.media3.datasource.TransferListener>()

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            listeners += transferListener
            delegateDefault.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase()
            val chosen: DataSource = when (scheme) {
                "smb" -> SmbDataSource().also { ds -> listeners.forEach { ds.addTransferListener(it) } }
                "ftp" -> FtpDataSource().also { ds -> listeners.forEach { ds.addTransferListener(it) } }
                else -> delegateDefault
            }
            active = chosen
            return chosen.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = active?.uri

        override fun close() {
            active?.close()
            active = null
        }
    }
}

@OptIn(UnstableApi::class)
private class SmbDataSource : BaseDataSource(/* isNetwork = */ true) {
    private var smbClient: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var diskShare: DiskShare? = null
    private var smbFile: com.hierynomus.smbj.share.File? = null
    private var inputStream: InputStream? = null
    private var currentUri: Uri? = null
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri
        val host = uri.host ?: throw IOException("SMB host missing")
        val port = if (uri.port > 0) uri.port else 445
        val userInfo = uri.userInfo
        val user = userInfo?.substringBefore(':').orEmpty()
        val pass = userInfo?.substringAfter(':', "").orEmpty()
        val segments = uri.pathSegments
        if (segments.size < 2) throw IOException("SMB URI must include share and file path")
        val shareName = segments.first()
        val filePath = segments.drop(1).joinToString("\\")

        val client = SMBClient().also { smbClient = it }
        val conn = client.connect(host, port).also { connection = it }
        val auth = if (user.isBlank()) AuthenticationContext.guest()
        else AuthenticationContext(user, pass.toCharArray(), "")
        val sess = conn.authenticate(auth).also { session = it }
        val share = (sess.connectShare(shareName) as DiskShare).also { diskShare = it }
        val file = share.openFile(
            filePath,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null
        ).also { smbFile = it }

        val totalSize = file.fileInformation.standardInformation.endOfFile
        val stream = file.inputStream
        if (dataSpec.position > 0) {
            stream.skip(dataSpec.position)
        }
        inputStream = stream
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            (totalSize - dataSpec.position).coerceAtLeast(0L)
        }
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) length
        else minOf(length.toLong(), bytesRemaining).toInt()
        val read = inputStream?.read(buffer, offset, toRead) ?: C.RESULT_END_OF_INPUT
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= read
        }
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        runCatching { inputStream?.close() }
        runCatching { smbFile?.close() }
        runCatching { diskShare?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        runCatching { smbClient?.close() }
        inputStream = null
        smbFile = null
        diskShare = null
        session = null
        connection = null
        smbClient = null
        transferEnded()
    }
}

@OptIn(UnstableApi::class)
private class FtpDataSource : BaseDataSource(/* isNetwork = */ true) {
    private var ftpClient: FTPClient? = null
    private var inputStream: InputStream? = null
    private var currentUri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri
        val host = uri.host ?: throw IOException("FTP host missing")
        val port = if (uri.port > 0) uri.port else 21
        val userInfo = uri.userInfo
        val user = userInfo?.substringBefore(':')?.ifBlank { "anonymous" } ?: "anonymous"
        val pass = userInfo?.substringAfter(':', "")?.ifBlank { "anonymous@warplayer" } ?: "anonymous@warplayer"
        val remotePath = uri.path ?: throw IOException("FTP path missing")

        val client = FTPClient().also { ftpClient = it }
        client.connect(host, port)
        if (!client.login(user, pass)) throw IOException("FTP login failed")
        client.enterLocalPassiveMode()
        client.setFileType(FTP.BINARY_FILE_TYPE)
        if (dataSpec.position > 0) {
            client.restartOffset = dataSpec.position
        }
        val stream = client.retrieveFileStream(remotePath)
            ?: throw IOException("FTP retrieveFileStream returned null")
        inputStream = stream
        transferStarted(dataSpec)
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val read = inputStream?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        runCatching { inputStream?.close() }
        runCatching { ftpClient?.completePendingCommand() }
        runCatching { ftpClient?.logout() }
        runCatching { ftpClient?.disconnect() }
        inputStream = null
        ftpClient = null
        transferEnded()
    }
}
