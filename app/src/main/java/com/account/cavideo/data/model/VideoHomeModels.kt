package com.account.cavideo.data.model

data class VideoHomeData(
    val baseUrl: String,
    val hot: List<VideoItem> = emptyList(),
    val hotFirstFull: Boolean = false,
    val categories: List<VideoHomeCategory> = emptyList(),
    val filters: List<VideoHomeFilterConfig> = emptyList(),
) {
    fun filterFor(categoryName: String): VideoHomeFilterConfig? =
        filters.firstOrNull { it.key.equals(categoryName.trim(), ignoreCase = true) }

    val isEmpty: Boolean
        get() = hot.isEmpty() && categories.isEmpty()
}

data class VideoHomeCategory(
    val name: String,
    val url: String = "",
    val ruleName: String = "",
    val works: List<VideoItem> = emptyList(),
    val firstFull: Boolean = false,
)

data class VideoHomeFilterOption(
    val id: String,
    val name: String,
)

data class VideoHomeFilterGroup(
    val paramKey: String,
    val options: List<VideoHomeFilterOption>,
)

data class VideoHomeFilterConfig(
    val key: String,
    val defaultUrl: String = "",
    val urlTemplate: String = "",
    val groups: List<VideoHomeFilterGroup> = emptyList(),
) {
    val hasOptions: Boolean
        get() = groups.any { it.options.isNotEmpty() }
}

data class VideoHomeCategoryState(
    val items: List<VideoItem> = emptyList(),
    val selectedFilters: Map<String, String> = emptyMap(),
    val activeUrl: String = "",
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
)
