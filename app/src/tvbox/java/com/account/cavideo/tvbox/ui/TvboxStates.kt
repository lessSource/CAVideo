package com.account.cavideo.tvbox.ui

import com.account.cavideo.tvbox.spider.SpiderVod

/** 首页状态流转里不依赖 Android 的部分。 */
internal object TvboxStates {

    /**
     * 配置刷新失败后的首页状态：
     * 资源仍在加载就继续转圈；原来的错误保留；什么都没有且无法再加载时明确报错。
     */
    fun afterRefreshFailed(
        before: BrowseState,
        now: BrowseState,
        busy: Boolean,
        willReload: Boolean,
        message: String,
    ): BrowseState = when {
        busy -> now.copy(loading = true)
        willReload -> now.copy(loading = true, error = null)
        now.list.isEmpty() && now.error == null -> now.copy(loading = false, error = before.error ?: message)
        else -> now.copy(loading = false)
    }

    /** 列表用 vodId + vodName 作 key，重复项会让 LazyGrid 崩溃。 */
    fun dedupe(list: List<SpiderVod>): List<SpiderVod> = list.distinctBy { it.vodId + it.vodName }
}
