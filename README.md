# 截图记账

iPhone 轻点背面三下，安卓下拉点「截图记账」。手机识别付款截图，把金额、商家和分类记进你的飞书账本。

安装文件免登录下载。**iPhone 可在飞书里复制账本**。首次取授权码、复制流水网址请用电脑。

### [iPhone 直接下载快捷指令](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger.shortcut)

用 Safari 点「下载」。先保存，备好授权码和网址再打开。**不用解压**。

### [安卓直接下载通用 APK](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.apk)

用手机浏览器下载，点下载记录里的 APK 安装。装好就能选图试识别。

- 手机建账 → [打开空白模板](https://my.feishu.cn/base/TOD7bnbVTa5PQZsfHUtcMdmznXe) · [复制步骤](#手机建账)
- 电脑备用 → [下载 .base](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/FeishuLedger.base) · [导入步骤](#电脑建账)
- 家人已有账本 → [受邀后取自己的授权码](#获取授权码)
- 手机设置 → [iPhone 三击](#苹果手机) · [安卓下拉](#安卓手机)

[国内下载与同版图解](https://cnb.cool/jietujizhang/download#README-ov-file)

点下载没反应？复制本页链接，在 Safari 或手机自带浏览器中打开。下面是放大的操作示意图。

## 手机建账

### 1. 复制一份自己的账本

在 iPhone 上用飞书 App 打开[空白账本](https://my.feishu.cn/base/TOD7bnbVTa5PQZsfHUtcMdmznXe)，登录自己的账号。如果先打开网页，选「在飞书中打开」。每个家庭只需建一本。家人已经邀请你时，直接去[获取授权码](#获取授权码)。

1. 点右上角 **··· → 更多 → 创建副本**。如果菜单里已有「创建副本」，直接点它。
2. 如有「复制范围」，选 **多维表格结构和所有记录**。模板有 0 笔消费，月报要用到 12 行月份参数。
3. 给副本起个好认的名字，例如「我的账本」，保存到自己的云盘。

<img src="docs/steps/copy.png" width="420" alt="复制范围示意，选择多维表格结构和所有记录">

**怎么确认复制成功？** 打开自己的副本，点标题下方的「家庭流水」，切换到「月度报表」。等页面加载完，在「近 12 个月」下方看记录数。

- 「家庭流水」显示 **0 条记录** 是正常的。
- 「月度报表」应显示 **12 条记录**，能看到「本月」「上月」等卡片。刚切换时可能暂时显示 0 条，等几秒再看。
- 有 12 条却只显示横线？先切到「收支看板」，再切回「月度报表」。月份和金额刷新后就可以了，不用重新复制。

<img src="docs/steps/months.png" width="420" alt="点标题下的表名切换到月度报表，核对近 12 个月共有 12 条记录">

复制成功就[继续第 2 步](#获取授权码)，无需再导入。

安卓飞书的复制流程尚未实测。如果找不到「创建副本」，或重新打开后月报仍是 0 条，请用下面的电脑方法。

## 电脑建账

### 备用方法 · 导入空白文件

在电脑浏览器打开本页，[下载 FeishuLedger.base](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/FeishuLedger.base)。保留文件后缀，无需双击打开。

登录自己的中国版飞书，进「多维表格」首页。点 **导入 Excel/在线表格**，选刚下载的文件，导入为新的多维表格。每个家庭只需导入一次。

<img src="docs/steps/import.png" width="420" alt="多维表格首页，点导入 Excel 或在线表格，选择 FeishuLedger.base">

导入后会看到「家庭流水」「月度报表」「收支看板」。流水是空的，月报里的 12 行月份请保留。

<a id="key"></a>

## 获取授权码

### 2. 在账本右上角找拼图

在电脑浏览器登录同一个飞书账号，打开**你复制或导入的那一本**。家人请打开受邀的账本，确认有管理权限。授权码和流水网址都要从同一本取。

点右上角的拼图图标，找 **自定义插件**。

<img src="docs/steps/pluginmenu.png" width="420" alt="点账本右上角的拼图，再选自定义插件">

点 **获取授权码**，复制 `pt-` 开头的完整内容。只填在自己的设备上，不要发到群里、评论区或在线转码网站。

<img src="docs/steps/auth.png" width="420" alt="点获取授权码，再复制自己的整段授权码">

- 找不到入口？在电脑端打开账本，看看插件市场右上角的「开发资源」。
- 显示 `has no permission`？确认当前账号是账本所有者或有管理权限。「可编辑」可能不够。[家人怎么加入](#家人共享)

### 3. 复制收支明细的网址

在**同一个账本**里，左侧点 **家庭流水**，再点 **收支明细**。看到商家、金额、分类这些列再复制。

<img src="docs/steps/view.png" width="420" alt="先选家庭流水，再选收支明细视图">

复制浏览器最上方的**完整网址**，保留问号后面的内容。

- Windows 先按 `Ctrl+L` 全选网址，再按 `Ctrl+C` 复制。
- Mac 先按 `⌘L` 全选网址，再按 `⌘C` 复制。

<img src="docs/steps/address.png" width="420" alt="地址格式示意，复制整条网址，保留 table 和 view 参数">

检查网址里有没有 `/base/` 和 `table=tbl`。如果只有分享短链、`/wiki/` 或看板地址，回到收支明细，在浏览器打开独立的多维表格。**不要照抄图里的省略号**。

## 手机填哪三项

先备好这三项，打开手机上的安装文件后再填。

1. **飞书授权码**　粘贴第 2 步的整段授权码。
2. **记账人称呼**　只填昵称，例如「小林」，最多 20 个字。可留空，默认用飞书显示名。
3. **流水表网址**　粘贴第 3 步的「收支明细」完整网址。**不要填公开模板的链接。**

<img src="docs/steps/inputs.png" width="420" alt="按顺序填自己的授权码、可选昵称和完整流水表网址">

**怎么从电脑复制到手机？** 可以把两个页面都留着，填到哪一栏就复制哪一项。Mac 和 iPhone 登录同一个 Apple 账户，开启 Wi-Fi、蓝牙和「接力」，在 Mac 复制后立即在 iPhone 粘贴。[通用剪贴板说明](https://support.apple.com/zh-cn/102430)

其他设备可以用自己已有的密码管理器，分开保存这两项再在手机上复制。也可以对照电脑输入授权码，注意大小写。第二栏只填称呼。

接下来只看你的手机 → [iPhone](#苹果手机) · [安卓](#安卓手机)

<a id="iphone"></a>

## 苹果手机

### 1. 打开下载的快捷指令

[用 Safari 下载快捷指令](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger.shortcut)。下载后，点 Safari 的下载按钮，打开 `ScreenshotLedger.shortcut`。找不到时，打开「文件」App，搜索 `ScreenshotLedger`。

<img src="docs/steps/file.png" width="420" alt="在下载项里轻点 ScreenshotLedger.shortcut">

按提示设置快捷指令，依次填 **授权码 → 称呼 → 网址**，完成添加。[对照三栏示意图](#手机填哪三项)

在「快捷指令」App 里找到新卡片。若名称是 `ScreenshotLedger`，可以改成「截图记账」。

### 2. 让轻点三下运行它

打开 **设置 → 辅助功能 → 触控 → 轻点背面 → 轻点三下**。也可以在设置里搜「轻点背面」。

点进「轻点三下」后，在**新页面**往下滑到「快捷指令」，点刚添加的那一条。右边出现勾就好了。别选系统的「截屏」，它只会截图。

<img src="docs/steps/back.png" width="420" alt="轻点三下，在快捷指令分组选中自己添加的截图记账">

### 3. 在付款页试一次

**请用一笔确实想记的消费。** 清晰的单笔可以直接入账，每笔都会附上整张压缩截图，家人也能看到图上的地址和其他订单。

停在付款成功页，快速轻点手机背面三下，保持页面不动。首次按系统提示允许取图和连接 `base-api.feishu.cn`。

**已有截图，或找不到「轻点背面」？** 在「照片」选一张 → 共享 → 选刚加的快捷指令。需要遮挡隐私时，先打码再共享。两种方法选一种就好。

[接着看怎么确认入账](#确认入账) · [填错了怎么改](#修改设置)

<a id="android"></a>

## 安卓手机

### 1. 安装并打开应用

[下载通用 APK](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.apk)。打开浏览器「下载」或文件管理的「下载」目录，点 `ScreenshotLedger-Android.apk`，按提示安装「截图记账」。

如果系统询问是否允许从这个来源安装，请先核对文件来自本项目。仅在确认来源后，按系统提示给当前浏览器或文件管理器临时授权，装完可关闭。遇到风险警告请先停止安装。

想先试试？**未连接账本时**点「选择一张截图」，看它读出的商家和金额。返回首页即可。

### 2. 连接自己的账本

点 **连接飞书账本**，按顺序填授权码、称呼和完整网址，再点 **检查并保存**。[对照三栏示意图](#手机填哪三项)

首页显示「已连接飞书」就对了。这一步只检查表头，不会写一笔测试账。

<img src="docs/steps/androidlink.png" width="420" alt="在截图记账首页点连接飞书账本，未连接时也可选择一张截图">

### 3. 把按钮放进下拉面板

打开 **下拉截屏设置**。「清晰单笔直接记入飞书」默认勾选。想每笔先核对，就点一下取消勾选。

- **安卓 13 及以上**　点「添加按钮」，再按系统提示确认。
- **安卓 7 至 12**　点「保存」。从屏幕顶部下拉两次，点编辑或铅笔，把「截图记账」拖到常用区。新版没看到按钮也可以这样做。
- **安卓 6**　直接用下方的相册方法。

<img src="docs/steps/pin.png" width="420" alt="安卓 13 及以上在下拉截屏设置里点添加按钮">

### 4. 回到付款页试一次

选一笔还没记过的消费。**每笔会附上完整截图**。如果图里有隐私，请先打码，再用下方相册方法。

停在付款成功页，从顶部下拉两次，点 **截图记账**。部分手机要从右上角下拉打开控制中心，没看到就左右翻页。首次若出现「截取当前屏幕」，点「继续」。

<img src="docs/steps/androidtile.png" width="420" alt="付款页下拉，点截图记账按钮">

如有范围选项，选 **整个屏幕**，再点「允许」或「立即开始」。应用只取一张图。开启直记后，清晰的单笔会自动入账。

<img src="docs/steps/permission.png" width="420" alt="系统提示时选择整个屏幕并允许截屏">

**相册方法**　分享图片到「截图记账」，或在应用里点「选择一张截图」。两种方式都要核对后点「记入飞书」。

## 确认入账

- **让你选数字**　点最终实付金额。比如原价 20 元、优惠 2 元，选 18 元。
- **识别到多笔**　默认都勾上。取消已记过或不需要的订单，iPhone 点「完成」，安卓点「记入飞书」。每笔单独一行，都附整张截图。iPhone 一次最多选 9 笔。
- **看到「已记账」**　点 **查看账单**。如需登录，请用有账本权限的飞书账号。

<img src="docs/steps/payment.png" width="420" alt="看到已记账提示后，点查看账单">

在「家庭流水 → 收支明细」核对最新一行的金额、商家、分类和记账人。识别有误时，直接点对应的单元格修改。

进「月度报表」看本月分类合计，进「收支看板」看图表。月份按**写入飞书的时间**计算。

**没看到成功提示？** 先查最新流水再试。微信付款页和订单页不会互相查重，同一笔只记一次。

## 修改设置

**iPhone**　打开「快捷指令」，在卡片右上角点 **···**。找到开头三个白色「文本」，只改对应的内容。上面的黄色说明不用动。点卡片中间会直接运行。

<img src="docs/steps/edit.png" width="420" alt="在快捷指令卡片点省略号，改称呼时只改第二个文本">

**安卓**　在「账本设置」里改完，再点「检查并保存」。改昵称只影响之后记的账。

<a id="family"></a>

## 家人共享

账本所有者在飞书右上角点「分享」，只邀请信任的家人。每人用**自己的授权码和称呼**，共用同一条流水表网址。要让家人自行生成授权码，需要管理权限，这也允许对方修改分享权限。

给朋友分享时，发本教程即可。朋友自行复制空白账本或导入模板，不要把已填授权码的指令或你的账本链接发出去。

## 常见问题

**需要付费或开通 AI 吗？** 这个工具免费，不用申请 AI 账号。文字识别在手机上完成，写入时会把明细和整张压缩截图上传到你自己的飞书。飞书的容量和权限取决于账号版本。

**只看到两个输入框？** 可能是已经指定账本的家用版。想自己建账，请下载本页提供的三栏版。

**点餐时记过了，付款后还要记吗？** 不用。只想记实付就等付完再截。已记了「未结账」的金额，直接去流水里改成最终付款金额即可。

**安卓能用背面手势吗？** 如果手机允许把手势绑定到应用快捷方式，可以试选「截当前屏记账」。只支持打开应用的机型请用下拉按钮。

## 其他下载

[带模板的 iPhone 压缩包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-iPhone.zip) · [安卓压缩包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.zip) · [安卓 ARM64 小包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android-arm64-v8a.apk) · [离线简版图解](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/Quickstart.html)

更新时沿用原账本。重新添加快捷指令前先确认能找回原来的三项设置，更新后检查轻点三下的绑定。

官方帮助 · [导入飞书](https://www.feishu.cn/hc/zh-CN/articles/360049067854) · [iPhone 下载项](https://support.apple.com/zh-cn/102440) · [轻点背面](https://support.apple.com/zh-cn/111772) · [安卓安装权限](https://support.google.com/android/answer/9457058?hl=zh-Hans)

## 项目说明

iPhone 使用系统「从图像提取文本」，安卓使用 APK 自带的 ML Kit 中文识别库。识别在手机上完成，结果可能有误。重复提交同一张图会尝试复用请求编号，仍请在重试前检查最新流水。

模板的「月度报表」覆盖本月与前 11 个月，包含收支、结余、笔数和 10 类支出。「收支看板」有 7 个图表。iPhone 以 iOS 18 为目标，安卓最低 Android 6。

[详细安装与排错](docs/setup.md) · [隐私说明](PRIVACY.md) · [实测范围](docs/verification.md) · [版本与下载](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest)

## 开发与许可

[可选建账 Skill](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/setup-feishu-ledger.zip) · [校验值](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/SHA256SUMS)

普通用户可按图解复制账本或导入文件。需要脚本建账的开发者可以查看[安装 Skill](skills/setup-feishu-ledger/SKILL.md)。已有账本无需再次建账。

源代码包括 [iPhone 快捷指令](ios/ScreenshotLedger.plist)、[安卓工程](android/)、[模板](template/)、[建账与恢复脚本](skills/setup-feishu-ledger/scripts/create_ledger.py)。详见[构建与测试](docs/development.md)。

本项目为独立开源工具，与飞书、Apple 和 Google 无官方隶属关系。自有代码采用 [MIT](LICENSE) 许可。部分识别与写入逻辑改编自 [报销记一笔](https://github.com/hhhhssss322/baoxiao-jizhang)，保留其 MIT 许可。参见[第三方说明](THIRD_PARTY_NOTICES.md)。
