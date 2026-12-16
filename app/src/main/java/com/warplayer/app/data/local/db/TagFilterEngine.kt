package com.warplayer.app.data.local.db

/**
 * Pure Kotlin filtering & organization logic for mood/tag search and vault folder breadcrumbs.
 * Kept framework-free so it is directly unit-testable.
 */
enum class TagMatchMode {
    AND,
    OR
}

object TagFilterEngine {
    /**
     * Filters [items] by [selectedTagIds] using [matchMode] (AND / OR), optional [mediaTypeFilter],
     * optional [searchQuery], and strict [allowedScope] isolation.
     */
    fun filterMedia(
        items: List<MediaItemEntity>,
        crossRefs: List<MediaTagCrossRef>,
        tags: List<TagEntity>,
        allowedScope: TagScope,
        selectedTagIds: Set<Long>,
        matchMode: TagMatchMode,
        mediaTypeFilter: MediaType? = null,
        searchQuery: String = ""
    ): List<MediaItemEntity> {
        val requiredSource = when (allowedScope) {
            TagScope.PUBLIC -> MediaSourceType.LOCAL_PUBLIC
            TagScope.PRIVATE -> MediaSourceType.VAULT_PRIVATE
        }
        val scopedTagIds = tags.asSequence()
            .filter { it.scope == allowedScope }
            .map { it.id }
            .toSet()

        val validSelectedTags = selectedTagIds.intersect(scopedTagIds)
        val tagsByMedia: Map<String, Set<Long>> = crossRefs
            .asSequence()
            .filter { it.tagId in scopedTagIds }
            .groupBy({ it.mediaId }, { it.tagId })
            .mapValues { it.value.toSet() }

        val tagNamesByMedia: Map<String, List<String>> = run {
            val nameMap = tags.filter { it.scope == allowedScope }.associate { it.id to it.name }
            tagsByMedia.mapValues { (_, ids) -> ids.mapNotNull { nameMap[it] } }
        }

        val normalizedQuery = searchQuery.trim().lowercase()

        return items.filter { item ->
            if (item.sourceType != requiredSource) return@filter false
            if (mediaTypeFilter != null && item.mediaType != mediaTypeFilter) return@filter false

            val itemTags = tagsByMedia[item.id].orEmpty()
            val matchesTags = when {
                validSelectedTags.isEmpty() -> true
                matchMode == TagMatchMode.AND -> validSelectedTags.all { it in itemTags }
                else -> validSelectedTags.any { it in itemTags }
            }
            if (!matchesTags) return@filter false

            if (normalizedQuery.isEmpty()) return@filter true

            item.title.lowercase().contains(normalizedQuery) ||
                (item.artist?.lowercase()?.contains(normalizedQuery) == true) ||
                (item.album?.lowercase()?.contains(normalizedQuery) == true) ||
                item.folderName.lowercase().contains(normalizedQuery) ||
                tagNamesByMedia[item.id].orEmpty().any { it.lowercase().contains(normalizedQuery) }
        }
    }

    /**
     * Resolves the breadcrumb trail from root down to [currentFolderId] inside a vault.
     * Guards against cycles.
     */
    fun buildBreadcrumbs(
        allFolders: List<VaultFolderEntity>,
        currentFolderId: Long?
    ): List<VaultFolderEntity> {
        if (currentFolderId == null) return emptyList()
        val byId = allFolders.associateBy { it.id }
        val trail = mutableListOf<VaultFolderEntity>()
        val visited = mutableSetOf<Long>()
        var cursor: Long? = currentFolderId
        while (cursor != null && cursor !in visited) {
            visited += cursor
            val folder = byId[cursor] ?: break
            trail.add(folder)
            cursor = folder.parentId
        }
        return trail.reversed()
    }

    /**
     * Checks whether moving [folderId] into [targetParentId] would create a cycle.
     */
    fun wouldCreateCycle(
        allFolders: List<VaultFolderEntity>,
        folderId: Long,
        targetParentId: Long?
    ): Boolean {
        if (targetParentId == null) return false
        if (folderId == targetParentId) return true
        val byId = allFolders.associateBy { it.id }
        val visited = mutableSetOf<Long>()
        var cursor: Long? = targetParentId
        while (cursor != null && cursor !in visited) {
            if (cursor == folderId) return true
            visited += cursor
            cursor = byId[cursor]?.parentId
        }
        return false
    }
}
