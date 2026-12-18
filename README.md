> 原版英文 README（已移除发布平台链接）请见：[README-en.md](./README-en.md)（原 README）

[<img width="100%" height="auto" src="/screenshots/en/github-screenshot.png" alt="Buckwheat 标志与应用截图" />](https://buckwheat.app/)

[![Crowdin 本地化][localization-badge]](https://translate.buckwheat.app)

[**Buckwheat**](https://buckwheat.app) 是一款帮助你理性消费的记账应用。
记下每一笔支出能让你保持清醒，清楚了解自己还能花多少、该怎么花。

打算出差或度假？Buckwheat 可以帮你在旅途中控制开支、省下预算。

### 与上游的区别

本仓库基于上游 [danilkinkin/buckwheat](https://github.com/danilkinkin/buckwheat) 修改，与上游的主要区别如下：

- **新增短信自动记账功能**：
  - 在「设置 → 短信自动记账」中开启后，仅在本机匹配**默认短信应用**的新通知，并在预算有效期内自动记入支出。
  - 支持配置多条 **RE2 正则表达式**规则，按顺序使用首条匹配结果；默认以第 1 捕获组作为金额、第 2 捕获组作为可选备注，也支持使用 `(?P<amount>…)` 和 `(?P<comment>…)` 命名捕获组，并在编辑器中提供不入账的实时测试预览。
  - 仅保留支出金额、可选备注以及用于去重的消息摘要，不留存原始短信正文；支持记账成功通知、跨零点未结算时段的支出归属，以及自动刷新桌面微件。
- **独立包名与构建配置**：
  - 应用包名添加了自定义后缀（`com.danilkinkin.buckwheat.shihcheeng` / `.shihcheeng.debug`），可与上游原版并存安装。
  - 移除了上游原有各应用商店及发布平台的下载入口。

**注意：本软件没有网络权限，故而不用害怕自己隐私暴露。**

以下是原作者的话

----

### 开发初衷

几年前，我曾使用过 [tzlvt](https://www.fuckgrechka.ru/tzlvt/) 这款应用。我很喜欢它的理念，它帮助我学会了如何管理资金。后来我决定进一步改进这个想法，这也激发我开发了 Buckwheat。

### 翻译

如果你的语言缺失或尚未翻译完整，欢迎通过 [Crowdin 平台](https://translate.buckwheat.app) 协助上游项目进行翻译。

### 赞助与支持

如果你想支持原作者的工作，可以将本应用分享给朋友，或在[专门页面](https://buckwheat.app/contribute)查看其他支持方式。

### 其他信息

**媒体资料包（Press Kit）**：[Google Drive](https://drive.google.com/drive/folders/1DsVynLPhYvKJNIlFAz87GnK53ja3Suap?usp=sharing)

**隐私政策**：[点击阅读](./POLICY.md)

**开源协议**：[GNU GPL v3](LICENSE)

上游项目由 [Danil Зakhvatkin](https://github.com/danilkinkin) 与[各位贡献者](https://github.com/danilkinkin/buckwheat/graphs/contributors)共同开发。

[comment]: <> (Images)
[localization-badge]: https://badges.crowdin.net/buckwheat/localized.svg
