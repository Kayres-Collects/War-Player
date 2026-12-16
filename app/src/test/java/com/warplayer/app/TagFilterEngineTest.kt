package com.warplayer.app

import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaTagCrossRef
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.TagEntity
import com.warplayer.app.data.local.db.TagFilterEngine
import com.warplayer.app.data.local.db.TagMatchMode
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.local.db.VaultFolderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagFilterEngineTest {

    private val publicAudio1 = MediaItemEntity(
        id = "pub_a_1",
        title = "Midnight Rain",
        uri = "content://a/1",
        mediaType = MediaType.AUDIO,
        sourceType = MediaSourceType.LOCAL_PUBLIC,
        artist = "LoFi Beats"
    )
    private val publicVideo1 = MediaItemEntity(
        id = "pub_v_1",
        title = "Gym Motivation",
        uri = "content://v/1",
        mediaType = MediaType.VIDEO,
        sourceType = MediaSourceType.LOCAL_PUBLIC
    )
    private val privateAudio1 = MediaItemEntity(
        id = "vault_a_1",
        title = "Secret Voice Note",
        uri = "file:///vault/audio/1.mp3",
        mediaType = MediaType.AUDIO,
        sourceType = MediaSourceType.VAULT_PRIVATE
    )
    private val privateVideo1 = MediaItemEntity(
        id = "vault_v_1",
        title = "Private Clip",
        uri = "file:///vault/video/1.mp4",
        mediaType = MediaType.VIDEO,
        sourceType = MediaSourceType.VAULT_PRIVATE
    )

    private val tagChillPub = TagEntity(id = 1L, name = "Chill", scope = TagScope.PUBLIC)
    private val tagNightPub = TagEntity(id = 2L, name = "Late Night", scope = TagScope.PUBLIC)
    private val tagHypePub = TagEntity(id = 3L, name = "Hype", scope = TagScope.PUBLIC)
    private val tagChillPriv = TagEntity(id = 10L, name = "Chill", scope = TagScope.PRIVATE)
    private val tagDeepPriv = TagEntity(id = 11L, name = "Deep", scope = TagScope.PRIVATE)

    private val allItems = listOf(publicAudio1, publicVideo1, privateAudio1, privateVideo1)
    private val allTags = listOf(tagChillPub, tagNightPub, tagHypePub, tagChillPriv, tagDeepPriv)
    private val crossRefs = listOf(
        MediaTagCrossRef("pub_a_1", 1L),
        MediaTagCrossRef("pub_a_1", 2L),
        MediaTagCrossRef("pub_v_1", 3L),
        MediaTagCrossRef("vault_a_1", 10L),
        MediaTagCrossRef("vault_a_1", 11L),
        MediaTagCrossRef("vault_v_1", 10L)
    )

    @Test
    fun publicSearchNeverLeaksPrivateItemsOrPrivateTags() {
        val result = TagFilterEngine.filterMedia(
            items = allItems,
            crossRefs = crossRefs,
            tags = allTags,
            allowedScope = TagScope.PUBLIC,
            selectedTagIds = setOf(10L), // private tag ID ignored in public scope
            matchMode = TagMatchMode.AND
        )
        assertTrue(result.all { it.sourceType == MediaSourceType.LOCAL_PUBLIC })
        assertEquals(2, result.size)
    }

    @Test
    fun privateSearchOnlyReturnsVaultItems() {
        val result = TagFilterEngine.filterMedia(
            items = allItems,
            crossRefs = crossRefs,
            tags = allTags,
            allowedScope = TagScope.PRIVATE,
            selectedTagIds = setOf(10L),
            matchMode = TagMatchMode.AND
        )
        assertEquals(setOf("vault_a_1", "vault_v_1"), result.map { it.id }.toSet())
    }

    @Test
    fun andVsOrTagMatchingWorksCorrectly() {
        val andRes = TagFilterEngine.filterMedia(
            items = allItems,
            crossRefs = crossRefs,
            tags = allTags,
            allowedScope = TagScope.PRIVATE,
            selectedTagIds = setOf(10L, 11L),
            matchMode = TagMatchMode.AND
        )
        assertEquals(listOf("vault_a_1"), andRes.map { it.id })

        val orRes = TagFilterEngine.filterMedia(
            items = allItems,
            crossRefs = crossRefs,
            tags = allTags,
            allowedScope = TagScope.PRIVATE,
            selectedTagIds = setOf(10L, 11L),
            matchMode = TagMatchMode.OR
        )
        assertEquals(setOf("vault_a_1", "vault_v_1"), orRes.map { it.id }.toSet())
    }

    @Test
    fun mediaTypeAndQuerySearchMatchesTagNamesAndArtists() {
        val byTagQuery = TagFilterEngine.filterMedia(
            items = allItems,
            crossRefs = crossRefs,
            tags = allTags,
            allowedScope = TagScope.PUBLIC,
            selectedTagIds = emptySet(),
            matchMode = TagMatchMode.AND,
            mediaTypeFilter = MediaType.AUDIO,
            searchQuery = "late night"
        )
        assertEquals(listOf("pub_a_1"), byTagQuery.map { it.id })
    }

    @Test
    fun vaultBreadcrumbsAndCycleDetectionWork() {
        val f1 = VaultFolderEntity(id = 1L, name = "Music", mediaType = MediaType.AUDIO, parentId = null)
        val f2 = VaultFolderEntity(id = 2L, name = "Late Night", mediaType = MediaType.AUDIO, parentId = 1L)
        val f3 = VaultFolderEntity(id = 3L, name = "Acoustic", mediaType = MediaType.AUDIO, parentId = 2L)
        val folders = listOf(f1, f2, f3)

        val trail = TagFilterEngine.buildBreadcrumbs(folders, 3L)
        assertEquals(listOf("Music", "Late Night", "Acoustic"), trail.map { it.name })

        assertTrue(TagFilterEngine.wouldCreateCycle(folders, folderId = 1L, targetParentId = 3L))
        assertTrue(TagFilterEngine.wouldCreateCycle(folders, folderId = 2L, targetParentId = 2L))
        assertFalse(TagFilterEngine.wouldCreateCycle(folders, folderId = 3L, targetParentId = 1L))
        assertFalse(TagFilterEngine.wouldCreateCycle(folders, folderId = 3L, targetParentId = null))
    }
}
