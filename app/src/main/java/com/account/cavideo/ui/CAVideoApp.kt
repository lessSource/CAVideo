package com.account.cavideo.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.account.cavideo.data.model.BackgroundPage
import com.account.cavideo.data.model.ListItemKind
import com.account.cavideo.data.model.VideoItem
import com.account.cavideo.data.model.listItemKind
import com.account.cavideo.data.model.toActorItem
import com.account.cavideo.ui.components.FloatingMiniPlayer
import com.account.cavideo.ui.components.GlassSurface
import com.account.cavideo.ui.components.LocalPlaceholderImageMode
import com.account.cavideo.ui.components.PageBackgroundContainer
import com.account.cavideo.ui.screens.detail.DetailScreen
import com.account.cavideo.ui.screens.home.HomeScreen
import com.account.cavideo.ui.screens.settings.HomeSourceSettingsScreen
import com.account.cavideo.ui.screens.mine.AboutScreen
import com.account.cavideo.ui.screens.settings.AppearanceSettingsScreen
import com.account.cavideo.ui.screens.settings.CacheCleanScreen
import com.account.cavideo.ui.screens.mine.MineScreen
import com.account.cavideo.ui.player.PlayerScreen
import com.account.cavideo.ui.screens.settings.PlayerSettingsScreen
import com.account.cavideo.ui.screens.mine.RecordScreen
import com.account.cavideo.ui.screens.rules.RuleManagerScreen
import com.account.cavideo.ui.screens.rules.RuleTestScreen
import com.account.cavideo.ui.screens.search.SearchScreen
import com.account.cavideo.tvbox.ui.TvboxRoot
import com.account.cavideo.ui.screens.mine.MakerProfileScreen
import com.account.cavideo.ui.screens.mine.UserProfileScreen
import com.account.cavideo.ui.theme.CAVideoTheme
import com.account.cavideo.ui.viewmodel.MainViewModel
import com.account.cavideo.util.debugPrint
import com.account.cavideo.data.engine.DuoduoPlayPages

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab("home", "发现", Icons.Rounded.Explore),
    BottomTab("tvbox", "影视仓", Icons.Rounded.LiveTv),
    BottomTab("mine", "我的", Icons.Rounded.Person),
)

@Composable
fun CAVideoApp(viewModel: MainViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsState()
    val toast by viewModel.toastMessage.collectAsState()
    val isMiniPlayerActive by viewModel.isMiniPlayerActive.collectAsState()
    val activeExoPlayer by viewModel.activeExoPlayer.collectAsState()
    val miniPlayerRequest by viewModel.playerRequest.collectAsState()
    val navController = rememberNavController()

    // 多多影视直接进入播放页，其他站点仍先进入详情页。
    val openVideoOrPlay: (VideoItem) -> Unit = { item ->
        if (item.listItemKind == ListItemKind.VIDEO && viewModel.isDuoduoVideo(item)) {
            if (navController.currentDestination?.route != "player") {
                viewModel.openDuoduoDirect(item)
                navController.navigate("player") { launchSingleTop = true }
            }
        } else {
            viewModel.openVideoDetail(item)
            navController.navigate("detail")
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toast) {
        if (!toast.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toast!!)
            viewModel.consumeToast()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    CAVideoTheme(themeMode = settings.themeMode) {
        CompositionLocalProvider(LocalPlaceholderImageMode provides settings.placeholderImageMode) {
            // 根容器高度固定为全屏：底部导航栏放在各主 Tab 各自的路由内部，
            // 路由切换时外层不再改变内容高度，避免二级页返回时被向上挤压。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = {
                        if (isTopLevelSwitch(
                                initialState.destination.route,
                                targetState.destination.route
                            )
                        ) {
                            fadeIn(tween(150))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { it },
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    exitTransition = {
                        if (isTopLevelSwitch(
                                initialState.destination.route,
                                targetState.destination.route
                            )
                        ) {
                            fadeOut(tween(150))
                        } else {
                            slideOutHorizontally(
                                targetOffsetX = { -it / 4 },
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    popEnterTransition = {
                        if (isTopLevelSwitch(
                                initialState.destination.route,
                                targetState.destination.route
                            )
                        ) {
                            fadeIn(tween(150))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { -it / 4 },
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    popExitTransition = {
                        if (isTopLevelSwitch(
                                initialState.destination.route,
                                targetState.destination.route
                            )
                        ) {
                            fadeOut(tween(150))
                        } else {
                            slideOutHorizontally(
                                targetOffsetX = { it },
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                ) {
                    composable("home") {
                        MainTabScaffold(
                            currentRoute = "home",
                            onSelectTab = { route ->
                                navController.navigate(route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        ) {
                            PageBackgroundContainer(settings.backgroundFor(BackgroundPage.HOME)) {
                                HomeScreen(
                                    viewModel = viewModel,
                                    onOpenSearch = {
                                        if (viewModel.searchState.value.fixedMode) {
                                            viewModel.resetSearchToDiscoverMode()
                                        }
                                        navController.navigate("search")
                                    },
                                    onOpenFixedList = { sourceId, title, listTarget, overrideUrl, categoryTypeId, initialFilters ->
                                        viewModel.openFixedList(
                                            sourceId = sourceId,
                                            title = title,
                                            listTarget = listTarget,
                                            overrideUrl = overrideUrl,
                                            categoryTypeId = categoryTypeId,
                                            initialFilters = initialFilters,
                                        )
                                        navController.navigate("search")
                                    },
                                    onOpenDetail = { item ->
                                        openVideoOrPlay(item)
                                    },
                                    onOpenRuleManager = { navController.navigate("rules") },
                                    onOpenHomeSourceSettings = { navController.navigate("home_source_settings") },
                                )
                            }
                        }
                    }
                    composable("record") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.RECORD)) {
                            RecordScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenDetail = { item ->
                                    openVideoOrPlay(item)
                                },
                                onResumePlay = { hist ->
                                    val historyItem = hist.toVideoItem()
                                    if (viewModel.isDuoduoVideo(historyItem)) {
                                        if (navController.currentDestination?.route != "player") {
                                            viewModel.openDuoduoDirect(historyItem, hist)
                                            navController.navigate("player") { launchSingleTop = true }
                                        }
                                    } else {
                                        val brokenDuoduo = DuoduoPlayPages.isLegacyBrokenHistoryUrl(
                                            sourceRuleId = hist.sourceRuleId,
                                            groupLabel = hist.groupLabel,
                                            sourceRuleName = hist.sourceRuleName,
                                            playUrl = hist.playUrl,
                                        )
                                        if (brokenDuoduo) {
                                            // 旧历史保存的是拼错的 token 地址，无法还原线路和集数，回到详情页重新选集
                                            openVideoOrPlay(hist.toVideoItem())
                                        } else {
                                            viewModel.launchPlayer(
                                                item = hist.toVideoItem(),
                                                playUrl = hist.playUrl.ifBlank { hist.url },
                                                episodeName = hist.episodeName,
                                            )
                                            navController.navigate("player")
                                        }
                                    }
                                },
                            )
                        }
                    }
                    composable("mine") {
                        MainTabScaffold(
                            currentRoute = "mine",
                            onSelectTab = { route ->
                                navController.navigate(route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        ) {
                            PageBackgroundContainer(settings.backgroundFor(BackgroundPage.MINE)) {
                                MineScreen(
                                    viewModel = viewModel,
                                    onOpenRuleManager = { navController.navigate("rules") },
                                    onOpenPlayerSettings = { navController.navigate("player_settings") },
                                    onOpenAppearanceSettings = { navController.navigate("appearance_settings") },
                                    onOpenCacheClean = { navController.navigate("cache_clean") },
                                    onOpenAbout = { navController.navigate("about") },
                                    onOpenHomeSourceSettings = { navController.navigate("home_source_settings") },
                                    onOpenRecord = { navController.navigate("record") },
                                )
                            }
                        }
                    }
                    composable("tvbox") {
                        // 影视仓接入点：子页隐藏底栏，避免挡住播放进度条
                        var tvboxShowBottomBar by remember { mutableStateOf(true) }
                        MainTabScaffold(
                            currentRoute = "tvbox",
                            showBottomBar = tvboxShowBottomBar,
                            onSelectTab = { route ->
                                navController.navigate(route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        ) {
                            PageBackgroundContainer(settings.globalBackground) {
                                TvboxRoot(onShowBottomBar = { tvboxShowBottomBar = it })
                            }
                        }
                    }
                    composable("search") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.SEARCH)) {
                            SearchScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenRuleManager = { navController.navigate("rules") },
                                onOpenDetail = { item ->
                                    debugPrint(item, "item")
                                    when (item.listItemKind) {

                                        ListItemKind.USER -> {
                                            viewModel.openUserProfile(
                                                item.toActorItem(),
                                                item.sourceRuleId.ifBlank { item.groupLabel })
                                            navController.navigate(item.listItemKind.detailRoute)
                                        }

                                        ListItemKind.MAKER -> {
                                            viewModel.openMakerProfile(item)
                                            navController.navigate(item.listItemKind.detailRoute)
                                        }

                                        ListItemKind.VIDEO -> openVideoOrPlay(item)
                                    }
                                },
                            )
                        }
                    }
                    composable("detail") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.DETAIL)) {
                            DetailScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onPlay = { item, url, epName, eps, idx ->
                                    viewModel.launchPlayer(item, url, epName, eps, idx)
                                    navController.navigate("player")
                                },
                                onOpenRelated = { related ->
                                    if (related.listItemKind == ListItemKind.VIDEO && viewModel.isDuoduoVideo(related)) {
                                        openVideoOrPlay(related)
                                    } else {
                                        // 相关推荐仍在当前详情页内切换，不额外压一层详情
                                        viewModel.openVideoDetail(related)
                                    }
                                },
                                onOpenActor = { actor, groupLabel ->
                                    viewModel.openUserProfile(actor, groupLabel)
                                    navController.navigate("user_profile")
                                },
                            )
                        }
                    }
                    composable("user_profile") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.DETAIL)) {
                            UserProfileScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenDetail = { work ->
                                    openVideoOrPlay(work)
                                },
                            )
                        }
                    }
                    composable("maker_profile") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.DETAIL)) {
                            MakerProfileScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenDetail = { work ->
                                    openVideoOrPlay(work)
                                },
                            )
                        }
                    }
                    composable("player") {
                        PageBackgroundContainer(settings.globalBackground) {
                            com.account.cavideo.ui.player.PlayerRoute(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onEnterMiniPlayer = { navController.popBackStack() },
                            )
                        }
                    }
                    composable("player_settings") {
                        val current by viewModel.settings.collectAsState()
                        PageBackgroundContainer(current.backgroundFor(BackgroundPage.MINE)) {
                            PlayerSettingsScreen(
                                settings = current,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable("appearance_settings") {
                        val current by viewModel.settings.collectAsState()
                        PageBackgroundContainer(current.backgroundFor(BackgroundPage.MINE)) {
                            AppearanceSettingsScreen(
                                settings = current,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable("about") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.MINE)) {
                            AboutScreen(onBack = { navController.popBackStack() })
                        }
                    }
                    composable("cache_clean") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.MINE)) {
                            CacheCleanScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable("home_source_settings") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.MINE)) {
                            HomeSourceSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable("rules") {
                        PageBackgroundContainer(settings.globalBackground) {
                            RuleManagerScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenTest = { navController.navigate("rule_test") },
                            )
                        }
                    }
                    composable("rule_test") {
                        PageBackgroundContainer(settings.globalBackground) {
                            RuleTestScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }

                // 全局提示：主 Tab 上抬到底部导航栏之上，二级页只避开系统导航栏
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (currentRoute in topLevelRoutes) 88.dp else 8.dp),
                )

                // 应用内悬浮小窗播放（仅在主动点击「小窗」后于非播放页显示，点关闭即彻底销毁）
                val miniPlayer = activeExoPlayer
                val miniReq = miniPlayerRequest
                if (isMiniPlayerActive && currentRoute != "player" && miniPlayer != null && miniReq != null) {
                    FloatingMiniPlayer(
                        exoPlayer = miniPlayer,
                        title = miniReq.videoItem.name,
                        episodeName = miniReq.episodeName,
                        onExpand = {
                            viewModel.restoreFromMiniPlayer()
                            navController.navigate("player") {
                                launchSingleTop = true
                            }
                        },
                        onClose = {
                            viewModel.stopAndClosePlayer()
                        },
                    )
                }
            }
        }
    }
}

private val topLevelRoutes = setOf("home", "tvbox", "mine")

private fun isTopLevelSwitch(from: String?, to: String?): Boolean {
    return from in topLevelRoutes && to in topLevelRoutes
}

/**
 * 主 Tab（home / tvbox / mine）内部的脚手架：底部导航栏随该路由一起参与切换动画，
 * 不会影响外层 NavHost 容器的高度。
 */
@Composable
private fun MainTabScaffold(
    currentRoute: String,
    onSelectTab: (String) -> Unit,
    showBottomBar: Boolean = true,
    content: @Composable () -> Unit,
) {
    Scaffold(
        bottomBar = {
            if (!showBottomBar) return@Scaffold
            // 悬浮玻璃胶囊底栏：左右与底部留边距，内容从其下方透出
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(55.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val highlight by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                },
                                animationSpec = tween(220),
                                label = "tabHighlight",
                            )
                            val contentColor by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(220),
                                label = "tabContent",
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(highlight)
                                    .clickable { if (!selected) onSelectTab(tab.route) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentColor,
                                )
                            }
                        }
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        @Suppress("UNUSED_PARAMETER")
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}


