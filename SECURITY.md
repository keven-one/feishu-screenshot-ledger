# 安全反馈与下载校验

请只使用本项目发布的未配置安装包。公开 Issue、讨论、截图和日志里请勿包含任何授权码、个人账本标识、成员信息、消费详情或订单原图。报告问题请用虚构商家和金额复现。若误发个人授权码，请先在飞书撤销或更新。

安卓签名证书的 SHA-256 指纹为

```text
cf34adad5754e016d22f1f3b1d516bf898f6275615d57848f7f0414d6dfc4211
```

在安装了 Android SDK Build Tools 的电脑上可以核验签名。每个发布版本还提供 `SHA256SUMS`，可在同一目录核对下载文件。

```sh
apksigner verify --verbose --print-certs ScreenshotLedger-Android.apk
shasum -a 256 ScreenshotLedger-Android.apk
```

Windows PowerShell 可使用 `Get-FileHash .\ScreenshotLedger-Android.apk -Algorithm SHA256`。核对后再安装，保留系统安全扫描。更新时请保持相同应用包名和签名证书。
