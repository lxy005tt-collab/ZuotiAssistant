package `fun`.kirari.hanako.feature.settings.ui.settings

import androidx.compose.runtime.Composable

@Composable
internal fun TestCertificateSwitch(
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    SwitchSettingRow(
        title = "允许此地址使用用户安装的 CA",
        subtitle = "仅限此提供方当前的 HTTPS 地址。使用设备证书库校验证书链和域名。仅在信任设备上的用户证书时开启，修改地址后自动关闭。",
        checked = enabled,
        onCheckedChange = onChange
    )
}
