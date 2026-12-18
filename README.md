# 截图记账

截一张付款凭证或订单列表，把金额、商家、分类和整张压缩截图记进**你自己的飞书多维表格**。支持 iPhone 轻点背面、安卓下拉截屏和两端的系统分享。家人可共用一本，朋友各自导入。中文界面，无广告，无需 AI 账号、付费模型或自建服务器。

[图文安装指南](docs/setup.md)　·　[下载最新版本](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest)　·　[隐私说明](PRIVACY.md)

## 第一次用

| 在哪里 | 下载什么 | 怎么做 |
| --- | --- | --- |
| 电脑上的飞书 | [空白账本 .base](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/FeishuLedger.base) | 用自己的账户打开「多维表格」，点「导入 Excel/在线表格」，导入为一份新文件。 |
| iPhone | [中文安装包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-iPhone.zip) 或 [单条快捷指令](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger.shortcut) | 打开指令，填下方三项。绑定轻点背面三下，或从「照片」共享一张图。 |
| 安卓 | [ARM64 小包，约 9.7 MB](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android-arm64-v8a.apk) · [通用包，约 22.3 MB](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.apk) | 选一个安装。连接账本，点「下拉截屏设置」。在付款页下拉，点「截图记账」并按系统提示允许截屏。 |

大多数近年的安卓手机可先选 ARM64，不确定架构或提示不兼容就选通用包。两种包都含离线中文识别库，安装时会解压。在未安装 Google Play 服务的原生 Android 13 模拟器上已通过断网识别测试。已装旧版安卓正式包的用户可直接覆盖升级，无需先卸载。

**每个家庭只需要导入一次。** iPhone 和[安卓完整安装包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.zip)都附有空白账本。受邀家人可跳过导入，直接在同一本账上获取自己的授权码。

想分享给朋友？把[安装指南](docs/setup.md)发给对方即可。对方下载模板并在自己的飞书中导入，就有了独立的账本。无需分享你的账本链接或填过授权码的指令。

### 手机填哪三项？

1. **飞书授权码（Key）**。电脑打开自己的账本，右上角「拼图」→「自定义插件」→「获取授权码」。粘贴 `pt-` 开头的整段。需要所有者或管理员权限。
2. **记账人称呼**。比如「小林」或「妈妈」，留空沿用飞书显示名。这里只填昵称。
3. **流水表网址**。电脑浏览器打开「家庭流水」→「收支明细」，复制含 `/base/` 与 `table=tbl…` 的完整网址，建议保留 `view=vew…`。目前支持中国版飞书的独立多维表格。

请只分享本仓库的空白版本。填过授权码的指令、家庭截图和私人账本链接不要上传到 GitHub 或发给 AI。

<img src="docs/images/ios-fields.png" width="285" alt="iPhone 设置示意，每项附近都有说明"> <img src="docs/images/android-review.png" width="247" alt="安卓核对多笔订单，默认全选"> <img src="docs/images/android-success.png" width="247" alt="写入后可查看账单或完成">

## 两个平台的使用区别

| 功能 | iPhone | 安卓 |
| --- | --- | --- |
| 入口 | 轻点背面三下，或共享照片 | Android 7 起可下拉截屏。Android 6 起支持分享或选图 |
| 文字识别 | 系统「从图像提取文本」 | 随 APK 安装的 ML Kit 中文模型 |
| 清晰单笔 | 可以直接写入 | 下拉截屏可直记。分享和选图要点「记入飞书」 |
| 金额不确定 | 从候选金额中点选一个，也能手动输入 | 核对页直接点金额按钮，再点「记入飞书」 |
| 多笔 | 默认勾选，可逐项取消，最多选 9 笔 | 默认勾选，可联动全选和逐项修改 |
| 成功后 | 「查看账单」打开 Safari，或「完成」 | 「查看账单」打开系统链接，或「完成」 |

**认出了几个价格，选哪个？** 实付、合计会优先列出。菜品价、优惠和总价在同一张图里时，点你要记的那个金额。一张图里能分清的多笔订单仍然默认全选，每单各记一笔。没有可选金额时才会直接要求输入。

**同一餐只记一次。** 还在加菜时，点餐页只有一笔明确金额，会预填餐费并标注「未结账」。如果想记最终支出，等付款后再截微信账单。比如原价 88.60 元，优惠 2 元，账单上显示 −86.60，就记 86.60 元。两张不同截图不会自动合并。

**安卓怎么少点几下？** 在「下拉截屏设置」打开「清晰单笔直接记入飞书」，把「截图记账」拖到快捷设置第一页。按系统提示允许一次截屏即可。如果系统能给应用快捷方式绑定手势，可试选「截当前屏记账」。各品牌支持情况不同，无法统一保证背面三击。详见[安卓设置图解](docs/setup.md#android)。

识别在设备上执行。两端使用同一套基础文字规则，安卓另有多次读数核对。金额、商家和分类都可能读错。**每条记录附整张压缩图**，账本成员可看到图里没选的订单、地址等信息。需要时先遮挡，再从相册分享。

同一张图重试会复用按明细生成的请求编号，不能保证绝无重复。不会查询过往消费做跨页面查重。微信付款凭证已记过的订单，在购物列表里请手动取消勾选。网络中断时先看飞书，避免重记。

## 空白模板包含什么

- 「家庭流水」有收支明细视图，最新记录排在前面，下载时 0 笔。
- 「月度报表」按飞书**入账时间**统计本月及前 11 个月，包含收支、结余、笔数和 10 类支出。请保留 12 行月份参数。
- 「收支看板」含本月收入、支出、结余、分类和成员分布、每月收支与结余趋势，共 7 个图表。

<img src="docs/images/month.png" width="690" alt="两条示例消费如何汇总到本月，实际下载文件无流水">

飞书的权限、容量和使用条件由各自账号决定。项目不会收取识别或订阅费用。iPhone 以 iOS 18 为目标，安卓最低 Android 6。可查看[实测范围和仍需真机检查的部分](docs/verification.md)。

## 其他下载与开发

[离线图文指南](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/Quickstart.html) · [带模板的安卓安装包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.zip) · [可选建账 Skill](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/setup-feishu-ledger.zip) · [校验值](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/SHA256SUMS)

普通用户按图文指南导入即可。需要脚本建账的开发者可以查看[安装 Skill](skills/setup-feishu-ledger/SKILL.md)。导入模板与脚本建账二选一。

源代码包括 [iPhone 快捷指令](ios/ScreenshotLedger.plist)、[安卓工程](android/)、[模板](template/)、[建账与恢复脚本](skills/setup-feishu-ledger/scripts/create_ledger.py)。详见[构建与测试](docs/development.md)。

本项目为独立开源工具，与飞书、Apple 和 Google 无官方隶属关系。自有代码采用 [MIT](LICENSE) 许可。部分识别与写入逻辑改编自 [报销记一笔](https://github.com/hhhhssss322/baoxiao-jizhang)，保留其 MIT 许可。参见[第三方说明](THIRD_PARTY_NOTICES.md)。
