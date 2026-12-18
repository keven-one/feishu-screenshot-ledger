# 构建与测试

普通用户使用[安装指南](setup.md)中的下载包即可。开发前请使用合成数据，切勿把已经填过授权码的指令、手机账单、签名私钥或真实飞书配置放到代码目录里。

## 文件与数据流

- `ios/ScreenshotLedger.plist` 是未填写个人信息的完整快捷指令源文件。编辑时保留动作 UUID 和引用顺序。公开版的三个导入问题绑定到各自的「文本」，每个文本前紧挨一条注释。
- `scripts/sync-rules.py` 从源文件中取本地文字解析动作，移除无关提示并缩短引用。安卓 `RuleEngine` 只解释自己的动作白名单，规则文件不含网络动作或账户信息。
- 安卓 `MainActivity` 接收单张 `image/*` 的 `ACTION_SEND`，或者调用系统文件选择器。ML Kit 提取文字，按行与位置排序。多笔或读数可疑时会尝试另一个缩放比例。解析和网络操作在工作线程进行。页面重建时只恢复处理阶段的提示，避免重新处理上一次分享。
- `LedgerTileService` 由系统绑定。Android 7+ 的下拉按钮和 Android 7.1+ 的动态应用快捷方式打开未导出的 `CaptureActivity`。应用在进入系统授权前说明整张截屏的用途，可关闭单笔直记。每次授权后等待面板收起，前台服务 `ProjectionService` 使用一次系统许可，取得第一张有效图像就释放虚拟显示、关闭读取器并停止投影。只有可见像素的 RGBA 字节全为零时才等待初始化，必要时在同一个虚拟显示上重新连接一次读取器，不延长授权。进入受保护的核对页后，用户可从最近任务返回。取消下一次截屏保留上次核对状态，成功取到新图后移除旧任务。没有后台轮询或无障碍服务。Android 6 禁用这三个组件。
- `CapturePolicy` 只为主动截屏评估直记。两次独立读数需对应一笔相同的非零金额、店名、分类及方向，至少一次有明确支付成功提示或实付金额并附有已履约的状态。金额一致而店名不同时，可换第三种尺寸核对。金额冲突、多笔、锁屏、失焦、关闭直记和未连接时都不会自动提交。系统分享和选图始终走手动确认。
- `ReceiptImage` 在内存中读取同一份图片。直立的长截图可按重叠区域分段识别，文字行按中心位置分配给对应区域，再单独生成整张压缩附件。处理尺寸受手机内存限制。旧版安卓使用 AndroidX ExifInterface 处理 JPEG 方向。
- 点餐页在有就餐状态、点餐线索和唯一合格金额时才生成「未结账」候选行。该行复用多选确认，取消后无输出。微信账单上的负号扣款需紧邻原价标签，并同时有支付成功和账单详情线索。订单实付、冲突金额、退款和外币分别走原有核对分支。
- 付款与订单两条兜底路径共用候选金额格式。先排除常见时间、日期、交易编号、件数和订单角标，再提取货币标记、金额字段、小数和独立短整数。仅在这两条路径里执行，正数统一到两位小数并去重。实付与合计优先，带货币标记的价格、小数和短整数随后列出。`候选金额` 是单笔的备选值，`候选明细` 才代表逐项勾选的订单。
- 安卓从 `候选金额` 生成明细的 `amountOptions`。两个尺寸各读出不同金额时，只有能对应到同一行的候选才会合并。只有兜底提取出的数字不能成为直记证据。原解析已给出同额建议，且另一次独立读数有清晰付款凭证时，仍按 `CapturePolicy` 核对商家、方向和金额。
- `BranchName` 仅检查单张图里唯一的分店行。安卓用相同原图的局部读数交叉核对，至少两次读数一致才允许修正店名主体的一个汉字。分店后缀、数字、金额和上传的原图都不随之改变。
- `LedgerConfig` 仅接受中国版飞书独立多维表格网址，去掉无关查询参数。`LedgerStore` 使用 Android Keystore 的 AES-GCM 密钥加密保存三个设置。`HttpsTransport` 使用固定的 HTTPS 接口域名，关闭重定向。用户输入的网址不会成为授权请求的目标。
- `LedgerClient` 先上传一张 JPEG，再按选中明细逐条写入。同一批次中记录飞书已确认的行。`client_token` 使用图片和明细标识生成，部分失败时复用已上传附件，跳过已成功的原始索引。没有后台轮询、长期待发送队列或跨页面查重。进程终止时先在飞书确认结果。
- `template/FeishuLedger.base` 仅包含可导入的空白结构与月份参数。`skills/setup-feishu-ledger` 提供通过官方飞书 CLI 新建同等结构的可选途径，不接受用户已有表的链接作为写入目标。

## 源码验证

在仓库根目录使用 Python 3.9 或更新版本。以下脚本只依赖标准库。

```sh
python3 -m unittest discover -s tests
python3 scripts/sync-rules.py --check
python3 scripts/export-guide.py
python3 skills/setup-feishu-ledger/scripts/create_ledger.py --plan
```

修改本地识别规则时，同时更新动作区间和对应测试。同步脚本会检查列表取项、正则替换、条件和换行拆分等属性，遇到未支持的行为时应先更新安卓解释器，再运行 `python3 scripts/sync-rules.py` 生成安卓资源。修改后要确认没有把网络动作、密钥或账本设置放入该文件。

## iPhone

在有苹果「快捷指令」应用并能使用签名服务的 Mac 上执行。仅面向空白公开副本。脚本会调用苹果的 `shortcuts sign --mode anyone`，不会替换本机指令。

```sh
python3 scripts/build-shortcut.py
```

产物在 `build/截图记账.shortcut`。添加后的实际显示名称可能根据文件名变化，绑定轻点背面时选择刚导入的一条。若美化文案或插入注释，重新核对 `WFWorkflowImportQuestions` 的索引。不要在示例值或默认值中放入真实授权。

## 安卓

需要 JDK 17、Android SDK Platform 36、Build Tools 36.0.0。配置 `ANDROID_HOME` 或在不提交的 `android/local.properties` 设置 SDK 目录。Gradle Wrapper 校验指定发行包的 SHA-256。首次构建需要访问 Gradle、Google Maven 和 Maven Central。

```sh
cd android
./gradlew :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintRelease
./gradlew :app:assembleDebug :app:assembleRelease
./gradlew -PsplitAbi :app:assembleRelease
```

Windows 使用 `gradlew.bat`。本地调试包使用独立的 `.dev` 包名。正式构建产物 `app/build/outputs/apk/release/app-release-unsigned.apk` 需要使用你自己的证书签名。只有与之前安装版本签名相同的 APK 才能直接覆盖升级。请勿把自己的签名文件放入仓库。

发布时使用 `-PsplitAbi`。产物中的 `app-arm64-v8a-release-unsigned.apk` 只带 ARM64 识别库，`app-universal-release-unsigned.apk` 带四种架构。两者分别签名后发布。安装包压缩本地识别库，系统安装时解压对应架构。无需下载云端模型。

在专用测试模拟器上运行设备测试。测试会清空 **调试包** 的配置，导入并清理合成图片，使用进程内模拟接口。无需真实飞书账号。全套图片测试需要 API 29 以上。

```sh
./gradlew :app:connectedDebugAndroidTest
```

## 飞书请求

手机端使用本表的个人授权码。参考[飞书多维表格个人授权示例](https://github.com/Lark-Base-Team/lark-base-mcp-node-server)、[上传素材](https://open.feishu.cn/document/server-docs/docs/drive-v1/media/upload_all)和[新增记录](https://open.feishu.cn/document/server-docs/docs/bitable-v1/app-table-record/create)。

| 操作 | 请求 |
| --- | --- |
| 安卓验证字段 | `GET /bitable/v1/apps/{app}/tables/{table}/fields?page_size=100` |
| 附完整截图 | `POST /drive/v1/medias/upload_all`，使用 `bitable_image` 和当前多维表格标识 |
| 逐条新增 | `POST /bitable/v1/apps/{app}/tables/{table}/records?client_token={uuid}` |

接口前缀固定为 `https://base-api.feishu.cn/open-apis`。授权码只放进请求头。入账金额为 JSON 数值，分类、收支对应单选选项，成员可留空，付款截图为附件数组。收到成功状态和有效记录编号后才显示成功。

## 版本发布

1. 运行全部静态、模板和设备测试。检查源代码、发布包和 `.base` 解包后的所有层，确认没有真实成员、域名、令牌、个人截图、工作目录或智能体配置。
2. 核对模板在独立个人空间可导入，检查流水为零、月份参数为 0 到 11、7 个图表的数据源均为副本。不要直接发布飞书原始导出文件，它可能带有人员或账本元数据。
3. 生成未配置的苹果签名文件、离线图文指南、独立签名的安卓 APK、含模板的两个分平台 ZIP 和可选 Skill ZIP。用 `apksigner verify --verbose --print-certs` 核对 APK，并重新生成 `SHA256SUMS`。验证所有发布链接和下载内容。

发布范围不包括在线飞书账本。无论谁部署项目，都应使用自己的副本和授权。
