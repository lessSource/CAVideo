package com.account.cavideo.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.account.cavideo.ui.components.FloatingMiniPlayer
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
import com.account.cavideo.ui.screens.mine.UserProfileScreen
import com.account.cavideo.ui.theme.CAVideoTheme
import com.account.cavideo.ui.viewmodel.MainViewModel

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab("home", "发现", Icons.Rounded.Explore),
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
        // 根容器高度固定为全屏：底部导航栏放在 home / mine 各自的路由内部，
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
                        if (isTopLevelSwitch(initialState.destination.route, targetState.destination.route)) {
                            fadeIn(tween(150))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { it },
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    exitTransition = {
                        if (isTopLevelSwitch(initialState.destination.route, targetState.destination.route)) {
                            fadeOut(tween(150))
                        } else {
                            slideOutHorizontally(
                                targetOffsetX = { -it / 4 },
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    popEnterTransition = {
                        if (isTopLevelSwitch(initialState.destination.route, targetState.destination.route)) {
                            fadeIn(tween(150))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { -it / 4 },
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    popExitTransition = {
                        if (isTopLevelSwitch(initialState.destination.route, targetState.destination.route)) {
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
                            barActive = settings.backgroundFor(BackgroundPage.HOME).isActive,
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
                                onOpenSearch = { navController.navigate("search") },
                                onOpenDetail = { item ->
                                    viewModel.openVideoDetail(item)
                                    navController.navigate("detail")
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
                                viewModel.openVideoDetail(item)
                                navController.navigate("detail")
                            },
                            onResumePlay = { hist ->
                                viewModel.launchPlayer(
                                    item = hist.toVideoItem(),
                                    playUrl = hist.playUrl.ifBlank { hist.url },
                                    episodeName = hist.episodeName,
                                )
                                navController.navigate("player")
                            },
                        )
                        }
                    }
                    composable("mine") {
                        MainTabScaffold(
                            currentRoute = "mine",
                            barActive = settings.backgroundFor(BackgroundPage.MINE).isActive,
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
                    composable("search") {
                        PageBackgroundContainer(settings.backgroundFor(BackgroundPage.SEARCH)) {
                        SearchScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenRuleManager = { navController.navigate("rules") },
                            onOpenDetail = { item ->
                                viewModel.openVideoDetail(item)
                                navController.navigate("detail")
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
                                viewModel.openVideoDetail(related)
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
                                    viewModel.openVideoDetail(work)
                                    navController.navigate("detail")
                                },
                            )
                        }
                    }
                    composable("player") {
                        PlayerScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onEnterMiniPlayer = { navController.popBackStack() },
                        )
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

private val topLevelRoutes = setOf("home", "mine")

private fun isTopLevelSwitch(from: String?, to: String?): Boolean {
    return from in topLevelRoutes && to in topLevelRoutes
}

/**
 * 主 Tab（home / mine）内部的脚手架：底部导航栏随该路由一起参与切换动画，
 * 不会影响外层 NavHost 容器的高度。
 */
@Composable
private fun MainTabScaffold(
    currentRoute: String,
    barActive: Boolean,
    onSelectTab: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold(
        bottomBar = {
            // 外层 Box 负责底部间距和水平居中
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                // 悬浮圆角导航栏本体
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp), // 大圆角，接近胶囊
                    color = if (barActive) {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp, // 悬浮感
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            // 单个 Tab 项：图标 + 文字，选中态用胶囊背景
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable {
                                        if (!selected) onSelectTab(tab.route)
                                    },
                                shape = RoundedCornerShape(24.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                } else {
                                    Color.Transparent
                                },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
//                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}


//
//@Composable
//private fun MainTabScaffold(
//    currentRoute: String,
//    barActive: Boolean,
//    onSelectTab: (String) -> Unit,
//    content: @Composable () -> Unit,
//) {
//    Scaffold(
//        bottomBar = {
//            NavigationBar(
//                containerColor = if (barActive) {
//                    MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
//                } else {
//                    MaterialTheme.colorScheme.surface
//                },
//            ) {
//                bottomTabs.forEach { tab ->
//                    val selected = currentRoute == tab.route
//                    NavigationBarItem(
//                        selected = selected,
//                        onClick = {
//                            if (!selected) {
//                                onSelectTab(tab.route)
//                            }
//                        },
//                        icon = { Icon(tab.icon, contentDescription = tab.label) },
//                        label = { Text(tab.label) },
//                    )
//                }
//            }
//        },
//        contentWindowInsets = WindowInsets(0),
//        ) { innerPadding ->
//        // 只让出底部导航栏高度；顶部状态栏仍由各页面自己的 statusBarsPadding 处理
//        Box(
//            modifier = Modifier
//                .fillMaxSize()
//        ) {
//            content()
//        }
//    }
//}
