package com.warplayer.app.ui.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.TagFilterEngine
import com.warplayer.app.data.local.db.TagMatchMode
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.MediaItemRow
import com.warplayer.app.ui.components.TagColorPalette
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoodTagsScreen(
    repository: WarPlayerRepository,
    onPlayQueue: (List<MediaItemEntity>, Int, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val allPublicMedia by repository.observeAllPublicMedia().collectAsState(initial = emptyList())
    val publicTags by repository.observeTags(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val crossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())

    var selectedTagIds by remember { mutableStateOf(setOf<Long>()) }
    var matchMode by remember { mutableStateOf(TagMatchMode.AND) }
    var mediaTypeFilter by remember { mutableStateOf<MediaType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateTag by remember { mutableStateOf(false) }
    var editingTagsFor by remember { mutableStateOf<MediaItemEntity?>(null) }

    val tagsByMediaId = remember(publicTags, crossRefs) {
        val map = publicTags.associateBy { it.id }
        crossRefs.groupBy({ it.mediaId }, { map[it.tagId] }).mapValues { it.value.filterNotNull() }
    }

    val matchingMedia = remember(allPublicMedia, crossRefs, publicTags, selectedTagIds, matchMode, mediaTypeFilter, searchQuery) {
        TagFilterEngine.filterMedia(
            items = allPublicMedia,
            crossRefs = crossRefs,
            tags = publicTags,
            allowedScope = TagScope.PUBLIC,
            selectedTagIds = selectedTagIds,
            matchMode = matchMode,
            mediaTypeFilter = mediaTypeFilter,
            searchQuery = searchQuery
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        TopAppBar(
            title = { Text("Mood & Tags", fontWeight = FontWeight.Bold, color = TextPrimary) },
            actions = {
                IconButton(onClick = { showCreateTag = true }) {
                    Icon(Icons.Default.Add, contentDescription = "New Tag", tint = AccentOrange)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by mood, tag, title, artist...") },
                    singleLine = true,
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceCard)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Mood, null, tint = AccentOrange, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Your Mood / Tags", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        }
                        if (selectedTagIds.isNotEmpty()) {
                            TextButton(onClick = { selectedTagIds = emptySet() }) {
                                Text("Clear", color = AccentOrange)
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        publicTags.forEach { tag ->
                            val selected = tag.id in selectedTagIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedTagIds = if (selected) selectedTagIds - tag.id else selectedTagIds + tag.id
                                },
                                label = { Text("#${tag.name}") },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(tag.colorHex).copy(alpha = 0.28f),
                                    selectedLabelColor = Color(tag.colorHex)
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = matchMode == TagMatchMode.AND,
                            onClick = { matchMode = TagMatchMode.AND },
                            label = { Text("Match ALL") }
                        )
                        FilterChip(
                            selected = matchMode == TagMatchMode.OR,
                            onClick = { matchMode = TagMatchMode.OR },
                            label = { Text("Match ANY") }
                        )
                        Spacer(Modifier.weight(1f))
                        FilterChip(
                            selected = mediaTypeFilter == null,
                            onClick = { mediaTypeFilter = null },
                            label = { Text("All") }
                        )
                        FilterChip(
                            selected = mediaTypeFilter == MediaType.AUDIO,
                            onClick = { mediaTypeFilter = MediaType.AUDIO },
                            label = { Text("Audio") }
                        )
                        FilterChip(
                            selected = mediaTypeFilter == MediaType.VIDEO,
                            onClick = { mediaTypeFilter = MediaType.VIDEO },
                            label = { Text("Video") }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onPlayQueue(matchingMedia, 0, false) },
                        enabled = matchingMedia.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play All (${matchingMedia.size})")
                    }
                    OutlinedButton(
                        onClick = { onPlayQueue(matchingMedia, 0, true) },
                        enabled = matchingMedia.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Shuffle, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle Mood")
                    }
                }
            }

            if (matchingMedia.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No matching items", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tag your songs or videos from the library or switch to Match ANY.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                itemsIndexed(matchingMedia, key = { _, it -> it.id }) { idx, item ->
                    MediaItemRow(
                        item = item,
                        tags = tagsByMediaId[item.id].orEmpty(),
                        onClick = { onPlayQueue(matchingMedia, idx, false) },
                        onMenuClick = { editingTagsFor = item }
                    )
                }
            }
        }
    }

    if (showCreateTag) {
        var tagName by remember { mutableStateOf("") }
        var tagColor by remember { mutableLongStateOf(TagColorPalette.first()) }
        AlertDialog(
            onDismissRequest = { showCreateTag = false },
            title = { Text("Create Mood / Tag", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = tagName,
                        onValueChange = { tagName = it },
                        label = { Text("Tag name (e.g. Gym, Rainy, Anime)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TagColorPalette.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .clickable { tagColor = c }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (tagName.isNotBlank()) {
                        scope.launch { repository.createTag(tagName.trim(), tagColor, TagScope.PUBLIC, isMoodPreset = true) }
                        showCreateTag = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateTag = false }) { Text("Cancel") }
            }
        )
    }

    editingTagsFor?.let { item ->
        val assigned = tagsByMediaId[item.id].orEmpty().map { it.id }.toSet()
        TagPickerDialog(
            title = "Tags for ${item.title}",
            availableTags = publicTags,
            assignedTagIds = assigned,
            onToggleTag = { tag, add ->
                scope.launch {
                    if (add) repository.assignTagToMedia(listOf(item.id), tag.id)
                    else repository.removeTagFromMedia(item.id, tag.id)
                }
            },
            onCreateTag = { name, color ->
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PUBLIC)
                    if (id > 0) repository.assignTagToMedia(listOf(item.id), id)
                }
            },
            onDismiss = { editingTagsFor = null }
        )
    }
}
