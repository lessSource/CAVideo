package com.account.cavideo.tvbox.model

object TvboxSiteVisibility {
    fun visibleSites(all: List<TvboxSite>, hidden: Set<String>): List<TvboxSite> =
        all.filter { it.key !in hidden }

    fun pickSelected(all: List<TvboxSite>, hidden: Set<String>, preferred: String): TvboxSite? {
        val visible = visibleSites(all, hidden).filter { it.type == 3 && it.api.startsWith("csp_") }
        if (visible.isEmpty()) return null
        return visible.firstOrNull { it.key == preferred } ?: visible.first()
    }

    fun toggleHidden(hidden: Set<String>, key: String, hide: Boolean): Set<String> =
        if (hide) hidden + key else hidden - key
}
