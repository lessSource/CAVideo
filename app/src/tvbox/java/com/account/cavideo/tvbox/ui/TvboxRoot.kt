package com.account.cavideo.tvbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.account.cavideo.ui.components.AppDialog
import com.account.cavideo.ui.components.DialogActionButton

/**
 * 影视仓内部导航。
 * [onShowBottomBar]：仅主页为 true，浏览/搜索/管理/详情/播放为 false，供 CAVideoApp 隐藏底栏。
 */
@Composable
fun TvboxRoot(onShowBottomBar: (Boolean) -> Unit = {}) {
    val navController = rememberNavController()
    val browseVm: TvboxBrowseViewModel = viewModel()
    val trust by browseVm.trust.collectAsState()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val showBottom = route == "home" || route.isEmpty()
    DisposableEffect(showBottom) {
        onShowBottomBar(showBottom)
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose { onShowBottomBar(true) }
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            TvboxHomeScreen(
                viewModel = browseVm,
                onOpenSearch = { navController.navigate("search") },
                onOpenManage = { navController.navigate("manage") },
                onOpenDetail = { vodId ->
                    browseVm.openDetail(vodId)
                    navController.navigate("detail")
                },
            )
        }
        composable("search") {
            TvboxSearchScreen(
                viewModel = browseVm,
                onBack = { navController.popBackStack() },
                onOpenDetail = { siteKey, vodId ->
                    browseVm.openDetailFromSite(siteKey, vodId)
                    navController.navigate("detail")
                },
            )
        }
        composable("manage") {
            TvboxManageScreen(
                viewModel = browseVm,
                onBack = { navController.popBackStack() },
            )
        }
        composable("detail") {
            TvboxDetailScreen(
                viewModel = browseVm,
                onBack = { navController.popBackStack() },
                onPlayReady = { url, headers, title ->
                    val encoded = android.net.Uri.encode(url)
                    val h = android.net.Uri.encode(headers)
                    val t = android.net.Uri.encode(title)
                    navController.navigate("player?url=" + encoded + "&headers=" + h + "&title=" + t)
                },
            )
        }
        composable(
            route = "player?url={url}&headers={headers}&title={title}",
            // 返回时不做退出动画，播放画面随页面立即移除
            popExitTransition = { ExitTransition.None },
            arguments = listOf(
                navArgument("url") { type = NavType.StringType },
                navArgument("headers") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { e ->
            val url = android.net.Uri.decode(e.arguments?.getString("url").orEmpty())
            val headers = android.net.Uri.decode(e.arguments?.getString("headers").orEmpty())
            val title = android.net.Uri.decode(e.arguments?.getString("title").orEmpty())
            TvboxPlayerScreen(
                viewModel = browseVm,
                url = url,
                headerJson = headers,
                title = title,
                onBack = { navController.popBackStack() },
                onSwitchEpisode = { flag, episodes, index, epTitle ->
                    browseVm.resolvePlay(flag, episodes, index, epTitle)
                },
            )
        }
    }
    trust?.let { pending ->
        AppDialog(
            title = if (pending.previousSha256.isNullOrBlank()) "确认加载远程爬虫" else "远程爬虫已更新",
            subtitle = "将在本机执行该地址的代码，拥有应用同等权限。确认后会记住文件指纹，内容变化会再次询问。",
            onDismiss = { browseVm.dismissTrust() },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pending.jarUrl, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "SHA-256：" + pending.sha256,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pending.cleartext) {
                        Text(
                            "该地址是明文 HTTP，下载内容可能被中途替换。",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DialogActionButton("取消", onClick = { browseVm.dismissTrust() }, modifier = Modifier.weight(1f), filled = false)
                    DialogActionButton("确认加载", onClick = { browseVm.confirmTrust() }, modifier = Modifier.weight(1f), filled = true)
                }
            },
        )
    }
}
