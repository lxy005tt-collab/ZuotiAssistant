package `fun`.kirari.hanako.feature.overlay.window

import android.content.Context
import android.content.res.Configuration
import android.graphics.Outline
import android.os.Build
import android.util.DisplayMetrics
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.doOnDetach
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import `fun`.kirari.hanako.core.ui.theme.HanakoTheme
import `fun`.kirari.hanako.feature.overlay.presentation.OverlayViewModel
import `fun`.kirari.hanako.feature.overlay.state.OverlaySheetMode
import `fun`.kirari.hanako.feature.overlay.state.hasAnswerBubbleContent
import `fun`.kirari.hanako.feature.overlay.ui.OverlayPanel
import `fun`.kirari.hanako.feature.overlay.ui.OverlayBankSearch
import kotlin.math.roundToInt

/** Expands content inside the controls' window; never creates a second overlay. */
internal class PanelWindowController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val lifecycleOwner: LifecycleOwner,
    private val viewModelStoreOwner: ViewModelStoreOwner,
    private val savedStateRegistryOwner: SavedStateRegistryOwner,
    private val viewModel: OverlayViewModel,
    private val floatingWindow: BubbleWindowController
) {
    private var panelView: PanelRoot? = null
    private var mode = OverlaySheetMode.HOME
    private var closing = false
    private var keyboardBottom = 0
    private var contentHeight = 0
    private var contentKey: String? = null
    private var layoutKey: List<Any?>? = null
    private val repositionAfterMeasure = Runnable { reposition() }

    fun showOrUpdate(mode: OverlaySheetMode) {
        this.mode = mode
        val state = viewModel.uiState.value
        val key = when {
            state.settingsMenuVisible -> "settings"
            mode == OverlaySheetMode.QUESTION_BANK -> "search"
            else -> "$mode:${state.result?.id}:${state.composerVisible}"
        }
        if (key != contentKey) {
            contentKey = key
            contentHeight = 0
            if (state.settingsMenuVisible) hideKeyboard()
        }
        val reopening = closing
        if (closing) {
            closing = false
        }
        if (panelView == null) panelView = PanelRoot()
        val nextLayoutKey = listOf(mode, state.settingsMenuVisible, state.result?.id,
            state.hasAnswerBubbleContent(), state.composerVisible, state.cardExpanded,
            state.settings.floatingWindow.sizeScale, state.settings.floatingWindow.hiddenTools)
        if (reopening || nextLayoutKey != layoutKey) {
            layoutKey = nextLayoutKey
            reposition()
        }
    }

    fun reposition() {
        val root = panelView ?: return
        if (closing) return
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        fun cardDp(value: Int) = (value * density * viewModel.uiState.value.settings.floatingWindow.sizeScale).roundToInt()
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        var left = dp(8)
        var top = dp(32)
        var right = metrics.widthPixels - dp(8)
        var bottom = metrics.heightPixels - maxOf(dp(24), keyboardBottom) - dp(8)
        if (Build.VERSION.SDK_INT >= 30) {
            val current = windowManager.currentWindowMetrics
            val insets = current.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            left = current.bounds.left + insets.left + dp(8)
            top = current.bounds.top + insets.top + dp(8)
            right = current.bounds.right - insets.right - dp(8)
            bottom = current.bounds.bottom - maxOf(insets.bottom, keyboardBottom) - dp(8)
        }
        val safeArea = CardBounds(left, top, right.coerceAtLeast(left + 1), bottom.coerceAtLeast(top + 1))
        val state = viewModel.uiState.value
        root.updateHeader(floatingWindow.headerHeight, floatingWindow.headerSide, floatingWindow.buttonDiameter)
        if (state.settingsMenuVisible || mode == OverlaySheetMode.QUESTION_BANK) {
            val compact = compactPanelLayout(state.settings.floatingWindow, density,
                context.resources.configuration.fontScale, floatingWindow.headerHeight,
                floatingWindow.buttonDiameter, floatingWindow.headerSide, safeArea.width, safeArea.height)
            root.compactLayout = compact
            floatingWindow.showPanel(root, width = compact.width,
                height = if (state.settingsMenuVisible) compact.menuHeight else compact.searchHeight(contentHeight),
                bottomInset = 0, safeArea = safeArea)
            return
        }
        val result = mode == OverlaySheetMode.RESULT
        val showBody = !result || state.hasAnswerBubbleContent() || state.composerVisible
        val expanded = state.cardExpanded
        val composing = result && state.composerVisible
        val desiredHeight = when {
            composing && !state.hasAnswerBubbleContent() -> contentHeight.takeIf { it > 0 } ?: dp(70)
            composing -> contentHeight.takeIf { it > 0 } ?: dp(148)
            result -> contentHeight.takeIf { it > 0 } ?: dp(84)
            expanded -> cardDp(560)
            mode == OverlaySheetMode.HOME -> cardDp(260)
            mode == OverlaySheetMode.CROP -> cardDp(440)
            else -> cardDp(380)
        }
        // Scale the card's footprint, while measured content keeps its readable text size.
        val bottomInset = if (result) 0 else cardDp(6)
        val maxHeight = minOf(safeArea.height, when {
            expanded -> dp(620)
            result -> maxOf(dp(320), cardDp(440))
            else -> cardDp(620)
        }) - floatingWindow.headerHeight - bottomInset
        val width = when {
            expanded -> dp(408)
            composing -> maxOf(dp(328), cardDp(376))
            result -> maxOf(dp(264), cardDp(320))
            else -> cardDp(320)
        }
        floatingWindow.showPanel(root,
            width = width,
            bottomInset = bottomInset,
            height = desiredHeight.coerceIn(1, maxHeight.coerceAtLeast(1)),
            safeArea = safeArea,
            showBody = showBody)
    }

    fun hideWithAnimation() {
        val root = panelView ?: return
        if (closing) return
        closing = true
        hideKeyboard()
        floatingWindow.hidePanel(animate = true) {
            if (panelView === root && closing) clearPanelState()
        }
    }

    fun dismiss() {
        hideKeyboard()
        floatingWindow.hidePanel()
        clearPanelState()
    }

    fun prepareForCapture(keepVisible: Boolean) {
        if (keepVisible) hideKeyboard() else dismiss()
    }

    private fun clearPanelState() {
        panelView?.removeCallbacks(repositionAfterMeasure)
        panelView = null
        closing = false
        keyboardBottom = 0
        contentHeight = 0
        contentKey = null
        layoutKey = null
    }

    private fun updateContentHeight(height: Int) {
        if (height < 0 || (height == 0 && mode != OverlaySheetMode.QUESTION_BANK) || contentHeight == height) return
        contentHeight = height
        panelView?.apply {
            removeCallbacks(repositionAfterMeasure)
            postOnAnimation(repositionAfterMeasure)
        }
    }

    private inner class PanelRoot : BubblePanel(this@PanelWindowController.context) {
        private val search = ComposeView(context)
        private val sheet = ComposeView(context)
        var compactLayout by mutableStateOf<CompactPanelLayout?>(null)
        private var visibleWidth = 0

        // The editor keeps its final measured width and IME connection. Only reveal
        // the portion between the two moving buttons during opening and closing.
        override fun setVisualWidth(width: Int) {
            if (visibleWidth == width) return
            visibleWidth = width
            search.invalidateOutline()
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN && event.y < floatingWindow.headerHeight &&
                (event.x < floatingWindow.headerSide || event.x >= visibleWidth - floatingWindow.headerSide)) {
                return false
            }
            return super.dispatchTouchEvent(event)
        }

        fun updateHeader(height: Int, side: Int, diameter: Int) {
            val current = search.layoutParams as LayoutParams
            if (current.height == diameter && current.leftMargin == side && current.topMargin == (height - diameter) / 2) return
            // Match the circles painted inside the native tap targets, not the full header.
            search.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, diameter).apply {
                topMargin = (height - diameter) / 2
                leftMargin = side
                rightMargin = side
            }
            sheet.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
                topMargin = height
            }
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                viewModel.handlePanelBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        override fun onConfigurationChanged(newConfig: Configuration) {
            super.onConfigurationChanged(newConfig)
            post { reposition() }
        }
        init {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(viewModelStoreOwner)
            setViewTreeSavedStateRegistryOwner(savedStateRegistryOwner)
            search.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val width = (visibleWidth - 2 * floatingWindow.headerSide).coerceIn(0, view.width)
                    outline.setRoundRect(0, 0, width, view.height, view.height / 2f)
                }
            }
            search.clipToOutline = true
            search.setContent { HanakoTheme { OverlayBankSearch(viewModel) } }
            sheet.setContent {
                HanakoTheme {
                    OverlayPanel(viewModel, compactLayout, onDismiss = viewModel::closeSheet,
                        onContentHeightChanged = ::updateContentHeight)
                }
            }
            addView(search)
            addView(sheet)
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val ime = if (insets.isVisible(WindowInsetsCompat.Type.ime())) {
                    insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                } else 0
                if (keyboardBottom != ime) { keyboardBottom = ime; view.post { reposition() } }
                insets
            }
            if (Build.VERSION.SDK_INT >= 33) {
                doOnAttach {
                    val dispatcher = findOnBackInvokedDispatcher()
                    val callback = android.window.OnBackInvokedCallback { viewModel.handlePanelBack() }
                    dispatcher?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
                    doOnDetach { dispatcher?.unregisterOnBackInvokedCallback(callback) }
                }
            }
        }
    }

    private fun hideKeyboard() {
        val token = panelView?.windowToken ?: return
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(token, 0)
        panelView?.clearFocus()
    }
}
