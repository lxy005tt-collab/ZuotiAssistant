package `fun`.kirari.hanako.feature.overlay.window

import androidx.annotation.DrawableRes
import `fun`.kirari.hanako.R
import `fun`.kirari.hanako.core.data.AppSettings
import `fun`.kirari.hanako.core.data.FloatingWindowSettings
import `fun`.kirari.hanako.feature.overlay.state.BubbleMenuItem

/**
 * 悬浮球菜单条目配置
 *
 * @param item 菜单项标识
 * @param label 显示文本
 * @param iconRes 图标资源
 * @param isEnabled 是否可点击
 * @param isChecked 开关是否开启
 */
data class BubbleMenuEntry(
    val item: BubbleMenuItem,
    val label: String,
    @DrawableRes val iconRes: Int,
    val isEnabled: (AppSettings) -> Boolean = { true },
    val isChecked: (AppSettings) -> Boolean = { false }
)

/**
 * 悬浮球菜单注册表
 * 集中定义菜单顺序、图标与状态
 */
object BubbleMenuRegistry {
    fun hasVisibleTools(settings: FloatingWindowSettings) = entries.any { it.item.key !in settings.hiddenTools }

    fun showSearchField(settings: FloatingWindowSettings) = BubbleMenuItem.SearchBank.key !in settings.hiddenTools

    fun shortcuts(settings: FloatingWindowSettings) = entries.filter {
        it.item != BubbleMenuItem.SearchBank && it.item.key !in settings.hiddenTools
    }

    val entries: List<BubbleMenuEntry> = listOf(
        BubbleMenuEntry(item = BubbleMenuItem.ShowAnswer, label = "答案", iconRes = R.drawable.ic_bubble_answer),
        BubbleMenuEntry(item = BubbleMenuItem.SearchBank, label = "题库", iconRes = R.drawable.ic_bubble_bank),
        BubbleMenuEntry(item = BubbleMenuItem.NewConversation, label = "新题", iconRes = R.drawable.ic_bubble_new_conversation),
        BubbleMenuEntry(
            item = BubbleMenuItem.SelectRegion,
            label = "区域",
            iconRes = R.drawable.ic_bubble_crop
        ),
        BubbleMenuEntry(
            item = BubbleMenuItem.ToggleSearch,
            label = "联网",
            iconRes = R.drawable.ic_bubble_search,
            isChecked = { it.webSearch.enabled }
        ),
        // 语音识别功能暂未实现，暂时屏蔽，后续直接取消注释即可恢复
        // BubbleMenuEntry(
        //     item = BubbleMenuItem.VoiceRecognition,
        //     label = "语音",
        //     iconRes = R.drawable.ic_bubble_mic,
        //     isEnabled = { false },
        //     isChecked = { false }
        // ),
        BubbleMenuEntry(
            item = BubbleMenuItem.Exit,
            label = "退出",
            iconRes = R.drawable.ic_bubble_exit
        )
    )
}
