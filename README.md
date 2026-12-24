# 截图记账

iPhone 轻点背面三下，安卓下拉点「截图记账」。手机识别金额、商家和分类，记到自己的飞书账本。

**[手机版](#手机版)**　｜　[电脑版](#电脑版)

## 手机版

先下载，再建账。**首次取授权码和流水网址需要电脑**。已有这两项？直接看 [iPhone 设置](#苹果手机) 或 [安卓设置](#安卓手机)。

### [iPhone 直接下载快捷指令](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger.shortcut)

用 Safari 下载，先保存，填资料时再打开。无需解压。

### [安卓直接下载通用 APK](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.apk)

用手机浏览器下载，点下载记录里的 APK 安装。未连接账本也能试识别。

[国内下载与同版图解](https://cnb.cool/jietujizhang/download#README-ov-file)

点下载没反应？复制本页链接，在 Safari 或手机自带浏览器中打开。

- 第一次用 → [手机复制账本](#手机建账) · [电脑建账](#电脑建账)
- 已经有账本 → [电脑取授权码](#获取授权码) · [手机填哪三项](#手机填哪三项)
- 家人邀请了你 → [家人共享](#家人共享)，不用重复建账。

## 手机建账

### 1. 在飞书里打开模板

用 iPhone 登录自己的飞书，点 **[打开空白模板](https://my.feishu.cn/base/TOD7bnbVTa5PQZsfHUtcMdmznXe)**。如果先打开网页，选「在飞书中打开」。每个家庭只需建一本。

下面是 iPhone 飞书截图。红框圈出要点的位置，图中用已复制的空白账本演示。你从上面的模板开始即可。

点右上角的 **···**。

<img src="docs/steps/iosmenu.png" width="420" alt="飞书右上角的三个点">

点 **更多**。若菜单中已经看到「创建副本」，可直接点它。

<img src="docs/steps/iosmore.png" width="405" alt="在反馈下方点更多">

### 2. 保存自己的副本

在菜单中点 **创建副本**，不要选「转换为模板」。

<img src="docs/steps/ioscopy.png" width="420" alt="找到重命名下方的创建副本">

如果弹出「添加到多维表格空间」，第一次用可以保留 **新建多维表格空间**，点底部「确认」。已有自己的空间也可选用。

<img src="docs/steps/iosspace.png" width="420" alt="添加到多维表格空间时，首次可保留默认的新建选项">

如有「复制范围」，选 **多维表格结构和所有记录**。保存后打开自己的副本。模板没有消费记录，但月报需要预留的 12 行月份。

### 3. 检查月报有没有一起复制

打开副本。**家庭流水显示 0 条记录很正常**。点标题下方的小字 **家庭流水** 切换表格。

<img src="docs/steps/iosflow.png" width="420" alt="在副本标题下轻点家庭流水，空白流水为零条">

在侧栏点 **月度报表**。

<img src="docs/steps/iostables.png" width="420" alt="从家庭流水切到月度报表">

看「近 12 个月」下方。出现 **12 条记录**，并看到「本月」「上月」等卡片就好了。图中月份以截图时为准。

<img src="docs/steps/iosmonths.png" width="420" alt="月度报表里近 12 个月下方显示 12 条记录">

- 刚切换时可能暂时显示 0 条，等几秒再看。若只有横线，先切到「收支看板」，再切回「月度报表」。
- 安卓飞书的复制流程尚未实测。找不到「创建副本」或重开后月报仍是 0 条，请看 [电脑建账](#电脑建账)。已有流水时先保留原账本。

**复制成功？** 现在用电脑 [获取授权码和流水网址](#获取授权码)。不需要再导入文件。

## 手机填哪三项

从电脑拿到资料后，在手机上按这个顺序填。

1. **飞书授权码**　粘贴「获取授权码」复制出的完整内容。
2. **记账人称呼**　填昵称，例如「小林」，最多 20 个字。留空默认用飞书显示名。
3. **流水表网址**　粘贴自己账本「收支明细」的完整网址。**不要填公开模板的链接。**

**怎么从电脑复制到手机？** 可以把两个页面都留着，填到哪一栏就复制哪一项。Mac 和 iPhone 登录同一个 Apple 账户，开启 Wi-Fi、蓝牙和「接力」，在 Mac 复制后立即在 iPhone 粘贴。[通用剪贴板说明](https://support.apple.com/zh-cn/102430)

其他设备可以用自己已有的密码管理器，分开保存这两项再在手机上复制。也可以对照电脑输入授权码，注意大小写。第二栏只填称呼。

接下来只看你的手机 → [iPhone](#苹果手机) · [安卓](#安卓手机)

<a id="iphone"></a>

## 苹果手机

### 1. 打开下载的快捷指令

[用 Safari 下载快捷指令](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger.shortcut)。下载后，点 Safari 的下载按钮，打开 `ScreenshotLedger.shortcut`。找不到时，打开「文件」App，搜索 `ScreenshotLedger`。

按提示设置快捷指令，依次填 **授权码 → 称呼 → 网址**，完成添加。[对照填写说明](#手机填哪三项)

在「快捷指令」App 里找到新卡片。若名称是 `ScreenshotLedger`，可以改成「截图记账」。

### 2. 让轻点三下运行截图记账

先把快捷指令添加到 iPhone。然后打开 **设置**，跟着红框操作。

**① 点「辅助功能」**。在设置首页往下滑，它就在「通用」下面。

<img src="docs/steps/iosaccess.png" width="420" alt="设置首页，点通用下方的辅助功能">

**② 点「触控」**。在「辅助功能」里找到「动作交互」这一组。

<img src="docs/steps/iostouch.png" width="420" alt="辅助功能的动作交互分组中，点触控">

**③ 滑到页面底部，点「轻点背面」**。

<img src="docs/steps/iosbacktap.png" width="420" alt="触控页面底部，点轻点背面">

**④ 点「轻点三下」**。第一次设置时右边可能写着「无」。图中已经绑定成功，右边显示「截图记账」。

<img src="docs/steps/iostriple.png" width="420" alt="轻点背面设置，选择轻点三下">

**⑤ 往下滑，找到「快捷指令」分组**。跳过前面「系统」里的「截屏」，那一项只会截图。继续滑过「滚动手势」，就能看到下面这行小标题。

<img src="docs/steps/iosshortcuts.png" width="420" alt="轻点三下的操作列表，找到滚动手势下方的快捷指令分组">

**⑥ 点「截图记账」**。如果没改名，就选 `ScreenshotLedger`。右边出现蓝色对勾就设置好了。

<img src="docs/steps/iosledger.png" width="420" alt="快捷指令列表中，截图记账右侧显示蓝色对勾">

找不到这条指令？先打开「快捷指令」App，确认「所有快捷指令」里有这张卡片，再回到「轻点三下」页面查找。

### 3. 在付款页试一次

**请用一笔确实想记的消费。** 清晰的单笔可以直接入账，每笔都会附上整张压缩截图，家人也能看到图上的地址和其他订单。

停在付款成功页，快速轻点手机背面三下，保持页面不动。首次按系统提示允许取图和连接 `base-api.feishu.cn`。

如果打开了「轻点背面」里的「显示横幅」，看到下面的提示就说明三击已触发。是否入账请看「已记账」提示或飞书流水。

<img src="docs/steps/iosback.png" width="420" alt="iPhone 系统提示检测到轻点三下">

**已有截图，或找不到「轻点背面」？** 在「照片」选一张 → 共享 → 选刚加的快捷指令。需要遮挡隐私时，先打码再共享。两种方法选一种就好。

[接着看怎么确认入账](#确认入账) · [填错了怎么改](#修改设置)

<a id="android"></a>

## 安卓手机

以下是安卓 1.1.2 在模拟器中运行的应用截图。核对页使用测试订单。不同手机的系统弹窗可能略有不同。

### 1. 安装并打开应用

[下载通用 APK](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.apk)。打开浏览器「下载」或文件管理的「下载」目录，点 `ScreenshotLedger-Android.apk`，按提示安装「截图记账」。

如果系统询问是否允许从这个来源安装，请先核对文件来自本项目。仅在确认来源后，按系统提示给当前浏览器或文件管理器临时授权，装完可关闭。遇到风险警告请先停止安装。

想先试试？**未连接账本时**点「选择一张截图」，看它读出的商家和金额。返回首页即可。

### 2. 连接自己的账本

首页点 **连接飞书账本**。

<img src="docs/steps/androidhome.png" width="420" alt="安卓首页，点连接飞书账本">

按顺序填授权码、称呼和完整网址，再点 **检查并保存**。[对照填写说明](#手机填哪三项)

<img src="docs/steps/androidform.png" width="420" alt="在账本设置填好三项，再点检查并保存">

首页显示「已连接飞书」就对了。这一步只检查表头，不会写一笔测试账。

### 3. 把按钮放进下拉面板

回到首页，点 **下拉截屏设置**。

<img src="docs/steps/androidsettings.png" width="420" alt="首页第二个按钮为下拉截屏设置">

「清晰单笔直接记入飞书」默认勾选。想每笔先核对，就点一下取消勾选。

- **安卓 13 及以上**　点「添加按钮」，再按系统提示确认。
- **安卓 7 至 12**　点「保存」。从屏幕顶部下拉两次，点编辑或铅笔，把「截图记账」拖到常用区。新版没看到按钮也可以这样做。
- **安卓 6**　直接用下方的相册方法。

<img src="docs/steps/androidbutton.png" width="420" alt="安卓 13 及以上，核对是否开启单笔直记，再点添加按钮">

### 4. 回到付款页试一次

选一笔还没记过的消费。**每笔会附上完整截图**。如果图里有隐私，请先打码，再用下方相册方法。

停在付款成功页，从顶部下拉两次，点 **截图记账**。部分手机要从右上角下拉打开控制中心，没看到就左右翻页。首次若出现「截取当前屏幕」，点「继续」。

如有范围选项，选 **整个屏幕**，再点「允许」或「立即开始」。应用只取一张图。开启直记后，清晰的单笔会自动入账。

**相册方法**　分享图片到「截图记账」，或在应用里点「选择一张截图」。两种方式都要核对后点「记入飞书」。

安卓核对页可以取消不想记的订单。图中第二笔有两个候选金额，点正确的数字，核对合计再提交。

<img src="docs/steps/androidreview.png" width="420" alt="安卓多笔核对界面，全选与记入飞书按钮">

## 确认入账

- **让你选数字**　点最终实付金额。比如原价 20 元、优惠 2 元，选 18 元。
- **识别到多笔**　默认都勾上。取消已记过或不需要的订单，iPhone 点「完成」，安卓点「记入飞书」。每笔单独一行，都附整张截图。iPhone 一次最多选 9 笔。
- **看到「已记账」**　点 **查看账单**。如需登录，请用有账本权限的飞书账号。

iPhone 上，点下面这一行就能打开账本。

<img src="docs/steps/iosdone.png" width="420" alt="iPhone 记账完成菜单中的查看账单">

在「家庭流水 → 收支明细」核对最新一行的金额、商家、分类和记账人。识别有误时，直接点对应的单元格修改。

进「月度报表」看本月分类合计，进「收支看板」看图表。月份按**写入飞书的时间**计算。

**没看到成功提示？** 先查最新流水再试。微信付款页和订单页不会互相查重，同一笔只记一次。

## 修改设置

**iPhone**　打开「快捷指令」，在卡片右上角点 **···**。找到开头三个白色「文本」，只改对应的内容。上面的黄色说明不用动。点卡片中间会直接运行。

**安卓**　在「账本设置」里改完，再点「检查并保存」。改昵称只影响之后记的账。

## 电脑版

[切回手机版](#手机版)　｜　[已有账本，直接取码](#获取授权码)

手机复制成功或家人已经邀请你，就跳过建账。下面是飞书电脑网页版截图。

## 电脑建账

### 方法一　直接复制模板

登录自己的飞书，点 [打开空白账本](https://my.feishu.cn/base/TOD7bnbVTa5PQZsfHUtcMdmznXe)。点右上角 **···**，在菜单中选 **创建副本**。

<img src="docs/steps/pcmenu.png" width="276" alt="在飞书网页右上角点三个点，再点创建副本">

复制范围选 **多维表格结构和所有记录**，再点「复制」。这样才能保留月报的 12 行。保存后打开自己的副本。

<img src="docs/steps/pcscope.png" width="404" alt="选中多维表格结构和所有记录">

### 方法二　用文件导入

上面已复制成功就跳过。需要文件时，在电脑浏览器打开本页，[下载 FeishuLedger.base](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/FeishuLedger.base)，保留文件后缀。

进入 [飞书多维表格首页](https://my.feishu.cn/base/)，点 **导入 Excel/在线表格**。窗口较窄时，按钮可能只显示「导入 Excel/在线…」。

<img src="docs/steps/pcimport.png" width="273" alt="电脑浏览器中的导入 Excel 或在线表格按钮">

点 **上传文件**，选择刚下载的 `FeishuLedger.base`，导入为新的多维表格。按钮写的是 Excel，上传窗口也支持 .base。

<img src="docs/steps/pcupload.png" width="420" alt="上传文件下方列出了支持的多维表格 .base 格式">

### 检查账本

左侧点 **月度报表**，应看到从「本月」到「11 个月前」的 12 行。家庭流水为空，月报里的行请保留。

<img src="docs/steps/pcmonth.png" width="420" alt="左栏月度报表与右边近 12 个月视图">

<a id="key"></a>

## 获取授权码

### 1. 用电脑打开自己的账本

用与手机相同的飞书账号打开你**复制、导入或受邀管理的账本**。不要在公开模板里取码。以下两项必须来自同一本账。

点右上角的 **拼图图标**，位置在铃铛左边。

<img src="docs/steps/pcplugin.png" width="341" alt="分享按钮右侧，点铃铛左边的拼图图标">

在打开的面板底部点 **自定义插件**。

<img src="docs/steps/pccustom.png" width="417" alt="插件面板右下方的自定义插件">

点 **获取授权码**，复制 `pt-` 开头的完整内容。只填在自己的设备上，不要发到群聊或评论区。

<img src="docs/steps/pcauth.png" width="417" alt="自定义插件中点获取授权码">

- 找不到入口？看看插件市场右上角的「开发资源」。
- 显示 `has no permission`？请确认自己是所有者或管理员。[家人如何加入](#家人共享)

### 2. 复制收支明细的网址

左侧点 **家庭流水**，再点上方 **收支明细**。确认表头有「商家」「金额」等列。

<img src="docs/steps/pcview.png" width="420" alt="左侧选家庭流水，上方选收支明细">

复制浏览器地址栏里的**完整网址**，保留问号后面的内容。

- Windows 先按 `Ctrl+L`，再按 `Ctrl+C`。
- Mac 先按 `⌘L`，再按 `⌘C`。

检查网址中有没有 `/base/` 和 `table=tbl`。只有分享短链、`/wiki/` 或看板地址时，回到收支明细，在浏览器打开独立的多维表格。

### 3. 回手机完成设置

[三栏分别填什么](#手机填哪三项)　｜　[iPhone 三击](#苹果手机)　｜　[安卓下拉](#安卓手机)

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

[带模板的 iPhone 压缩包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-iPhone.zip) · [安卓压缩包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android.zip) · [安卓 ARM64 小包](https://github.com/keven-one/feishu-screenshot-ledger/releases/latest/download/ScreenshotLedger-Android-arm64-v8a.apk)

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
