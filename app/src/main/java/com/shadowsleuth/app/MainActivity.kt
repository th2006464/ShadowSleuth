package com.shadowsleuth.app

import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.shadowsleuth.app.ui.components.AppleScrollScreen
import com.shadowsleuth.app.ui.library.LibraryScreen
import com.shadowsleuth.app.ui.navigation.Screen
import com.shadowsleuth.app.ui.preview.PreviewScreen
import com.shadowsleuth.app.ui.results.ResultsScreen
import com.shadowsleuth.app.ui.search.SearchScreen
import com.shadowsleuth.app.ui.settings.SettingsScreen
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import com.shadowsleuth.app.ui.theme.ShadowSleuthTheme
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.ThemeViewModel
import com.shadowsleuth.app.viewmodel.ScanViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: ScanViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    private val deletePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            viewModel.retryPendingDelete()
        } else {
            viewModel.clearPendingDelete()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val missingPermissions = ScanViewModel.getAllRequiredPermissions()
            .filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            .toTypedArray()

        if (missingPermissions.isNotEmpty()) {
            permissionsLauncher.launch(missingPermissions)
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.pendingDeleteRequest.collect { intentSender ->
                    val request = IntentSenderRequest.Builder(intentSender).build()
                    deletePermissionLauncher.launch(request)
                }
            }
        }

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            ShadowSleuthTheme(themeMode = themeMode) {
                val navController = rememberNavController()
                MainApp(
                    navController = navController,
                    viewModel = viewModel,
                    themeViewModel = themeViewModel
                )
            }
        }
    }
}

// ── 主框架:底部标签 + 导航 ───────────────────────────────────────────────────

private data class TabItem(
    val screen: Screen,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun MainApp(
    navController: NavHostController,
    viewModel: ScanViewModel,
    themeViewModel: ThemeViewModel
) {
    val c = LocalAppleColors.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val scope = rememberCoroutineScope()

    val tabs = listOf(
        TabItem(Screen.Library, "相册", Icons.Filled.PhotoLibrary),
        TabItem(Screen.Results, "结果", Icons.Filled.ContentCopy),
        TabItem(Screen.Search, "搜索", Icons.Filled.Search)
    )
    val showTabBar = currentRoute in tabs.map { it.screen.route }

    Scaffold(
        bottomBar = {
            if (showTabBar) {
                AppleTabBar(
                    tabs = tabs,
                    currentRoute = currentRoute,
                    onSelect = { tab, selected ->
                        when {
                            selected && tab.screen == Screen.Results ->
                                viewModel.scrollToTopResults()
                            selected -> Unit
                            else -> navController.navigate(tab.screen.route) {
                                popUpTo(Screen.Library.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        },
        containerColor = c.bgGrouped
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Library.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Library.route) {
                LibraryScreen(
                    viewModel = viewModel,
                    onOpenSettings = { navController.navigate(Screen.Settings.route) }
                )
            }
            composable(Screen.Results.route) {
                ResultsScreen(
                    viewModel = viewModel,
                    onImageClick = { image ->
                        navController.navigate(Screen.Preview.createRoute(image.id.toString()))
                    }
                )
            }
            composable(Screen.Search.route) {
                SearchScreen(
                    viewModel = viewModel,
                    onImageClick = { image ->
                        navController.navigate(Screen.Preview.createRoute(image.id.toString()))
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    viewModel = viewModel,
                    themeViewModel = themeViewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Preview.route) { backStackEntry ->
                val imageId = backStackEntry.arguments?.getString("imageId")
                val image = imageId?.toLongOrNull()?.let { viewModel.findImageById(it) }
                if (image != null) {
                    // 左右滑动的照片序列:整库按保存时间升序(每次进入预览计算一次)
                    val swipeImages = remember(imageId) { viewModel.timeSortedLibrary() }
                    PreviewScreen(
                        image = image,
                        images = swipeImages,
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "图片未找到",
                            style = IosText.body,
                            color = c.label2
                        )
                    }
                }
            }
        }
    }
}

/**
 * iOS 风格底部标签栏(tab-bars.md):
 * - 3 个顶层入口,始终可见,填充图标;
 * - 选中 = systemBlue,未选中 = label2;点击当前标签回到顶部;
 * - 半透明底 + 顶部发丝线(导航属于功能层,内容不加玻璃效果)。
 */
@Composable
private fun AppleTabBar(
    tabs: List<TabItem>,
    currentRoute: String?,
    onSelect: (TabItem, Boolean) -> Unit
) {
    val c = LocalAppleColors.current
    Column(modifier = Modifier.fillMaxWidth().background(c.bgGrouped.copy(alpha = 0.97f))) {
        HorizontalDivider(color = c.separator, thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(52.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.screen.route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(tab, selected) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) c.accentText else c.label2,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        style = IosText.caption2,
                        color = if (selected) c.accentText else c.label2
                    )
                }
            }
        }
    }
}
