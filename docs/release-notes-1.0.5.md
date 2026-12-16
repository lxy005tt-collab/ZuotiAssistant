## Changelog

- 新增本地题库。可导入 TXT 或粘贴题目，选择分类，批量移动或整类删除。题库初始为空，历史问答单独检索。
- 悬浮窗支持即时搜索题库。可在「设置 → 更多 → 悬浮窗」选择常用功能，菜单随可见内容调整宽高。
- 点左球菜单中的「答案」即可输入问题。文字提问、连续截图和追问保留在同一段对话中，点「新题」重新开始。
- 改进输入框、答案工具栏和主页布局。悬浮窗权限管理移至「设置 → 更多 → 悬浮窗」。
- 多模态、文本和 OCR 可分别指定备用模型。主模型在输出前失败时，应用可向所选备用服务重发一次请求。请求可能包含截图和对话内容，备用服务可能单独计费。
- 改进流式回答中断提示和历史记录删除处理。模型与搜索服务的 API 密钥改用设备密钥加密保存。远程服务请使用 HTTPS 地址。

## 下载说明

| 使用场景 | 安装包 |
| --- | --- |
| 大多数手机，含本地中文 OCR | `ZuotiAssistant-1.0.5-full-arm64-v8a.apk` |
| 仅使用云端识别或多模态模型，体积更小 | `ZuotiAssistant-1.0.5-lite-arm64-v8a.apk` |
| 旧款 32 位设备 | `ZuotiAssistant-1.0.5-full-armeabi-v7a.apk` 或 `ZuotiAssistant-1.0.5-lite-armeabi-v7a.apk` |
| 已安装旧测试版或 dev-upgrade 兼容包的 64 位设备 | `ZuotiAssistant-1.0.5-full-dev-upgrade-arm64-v8a.apk` |

升级时请沿用原安装通道直接覆盖，保留设置、题库和历史记录。请勿先卸载应用。

[题库导入示例](https://github.com/lxy005tt-collab/ZuotiAssistant/blob/v1.0.5/docs/题库导入示例.txt) · [项目主页](https://github.com/lxy005tt-collab/ZuotiAssistant)

本项目基于 [HanakoAI](https://github.com/zyf2007/HanakoAI) 改良，保留原作者署名，沿用 [AGPL-3.0](https://github.com/lxy005tt-collab/ZuotiAssistant/blob/v1.0.5/LICENSE) 许可证。
