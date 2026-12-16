package `fun`.kirari.hanako.feature.home.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `fun`.kirari.hanako.platform.capture.ScreenCaptureManager
import `fun`.kirari.hanako.platform.capture.ScreenCaptureStartResult
import `fun`.kirari.hanako.core.data.AppSettings
import `fun`.kirari.hanako.core.data.ScreenCaptureMethod
import `fun`.kirari.hanako.core.model.ProcessingRoute
import `fun`.kirari.hanako.platform.capture.CaptureLaunchMode
import `fun`.kirari.hanako.feature.home.ui.components.HeroSection
import `fun`.kirari.hanako.feature.home.ui.components.HomeCardInset
import `fun`.kirari.hanako.feature.home.ui.components.HomeSettingRow

@Composable
internal fun HanakoHomeScreen(
    onOpenQuestionBank: () -> Unit,
    settings: AppSettings,
    overlayEnabled: Boolean,
    hasOverlayPermission: Boolean,
    onOpenOverlayPermission: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onSelectRoute: (ProcessingRoute) -> Unit,
    onSelectCaptureMethod: (ScreenCaptureMethod) -> Unit,
    onToggleStealth: (Boolean) -> Unit
) {
    HanakoHomeTheme {
        val context = LocalContext.current
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(HomeCardInset),
            verticalArrangement = Arrangement.spacedBy(HomeCardInset)
        ) {
            item {
                Surface(
                    onClick = onOpenQuestionBank,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    HomeSettingRow("题库搜索", "按分类整理题目，搜索已导入的题库") {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
            item {
                HeroSection(
                    overlayEnabled = overlayEnabled,
                    hasOverlayPermission = hasOverlayPermission,
                    captureMethod = settings.screenCaptureMethod,
                    stealthEnabled = settings.overlayStealthEnabled,
                    onToggleStealth = onToggleStealth,
                    staticModeEnabled = settings.automation.staticModeEnabled,
                    route = settings.processingRoute,
                    onSelectRoute = onSelectRoute,
                    onSelectCaptureMethod = onSelectCaptureMethod,
                    onOpenOverlayPermission = onOpenOverlayPermission,
                    onToggleOverlay = onToggleOverlay,
                    onStartAutoMode = {
                        if (!hasOverlayPermission) return@HeroSection
                        when (
                            val result = ScreenCaptureManager.requestStart(
                                context = context,
                                method = settings.screenCaptureMethod,
                                launchMode = CaptureLaunchMode.AUTO
                            )
                        ) {
                            ScreenCaptureStartResult.Started -> Unit
                            is ScreenCaptureStartResult.UserActionRequired -> {
                                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                            }
                            is ScreenCaptureStartResult.Failed -> {
                                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }
        }
    }
}
