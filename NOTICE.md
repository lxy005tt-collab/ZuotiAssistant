# 做题小助手（ZuotiAssistant）：项目来源与修改说明

本项目基于 [zyf2007/HanakoAI](https://github.com/zyf2007/HanakoAI) 改良，原项目及其贡献者的版权声明和提交历史予以保留。感谢原作者及所有上游贡献者。

做题小助手（ZuotiAssistant）由 [lxy005tt-collab](https://github.com/lxy005tt-collab) 独立维护，不是上游官方发行版。修改日期：2026-12-16。

主要修改包括：一体式双球悬浮窗、整屏截图直送 AI、流式答案与快捷操作、模型思考强度选择、Shizuku 截图支持、悬浮窗显示设置、主页调整、图标更新，以及移除 Kirari Network 专属服务接入。

本项目沿用 GNU Affero General Public License v3.0（AGPL-3.0），完整条款见 [LICENSE](LICENSE)。本软件不提供任何担保；复制、修改和分发须遵循该许可证。第三方依赖仍适用各自的许可证。

1.0.4 增加离线 MathJax 3.2.2 扩展公式渲染（Apache-2.0，原始许可见 `app/src/main/assets/mathjax/LICENSE`）及 AndroidSVG 1.4（Apache-2.0）；同时改良悬浮窗动画、边界定位与紧凑对话输入。

2026-12-12 增加本地题库导入、首页与悬浮窗实时搜索、历史问答匹配，并调整悬浮菜单和答案阅读布局。

2026-12-16 增加多模态、文本和 OCR 备用模型，支持请求失败时自动切换，修正删除提供方后的模型选择处理。同日更新题库分类管理、文字提问、悬浮窗自定义、凭据存储及网络连接设置。
