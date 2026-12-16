# Android 应用内更新

Android 从 [pan 固定直链](https://pan.dagongren.tech/f/lkeiv/shiguangschedule.json) 读取清单，再从清单中的 `downloadUrl` 下载 APK。清单位于网盘根目录的 `shiguangschedule.json`。请保留此文件及其直链，删除重建会导致已安装的客户端无法检查更新。

先用 Gradle 构建 `:androidApp:assembleRelease`，然后在仓库根目录运行（需要 Go）：

```bat
publish.bat -dry-run
publish.bat
```

- `-dry-run` 只检查配置、Gradle 版本和构建目录里的 APK，打印大小和 SHA-256；不访问网络。
- `publish.bat` 只把 APK 上传到 `https://pan.dagongren.tech`。不上传到 GitHub 或备用网盘，也不改线上更新清单。公网直链必须指向 pan；若 pan 重定向到自己的 139 存储，脚本只跟随受信的存储域名。完整下载的大小、SHA-256 均须匹配；通过后才会写 `.work/pan-release/shiguangschedule.json`。
- `build.bat release` 在成功构建后调用同一发布脚本，默认也只上传 APK。
- 准备上线时运行 `publish.bat -update-manifest -notes "更新说明"`。脚本会复用并重新校验同一构建的 APK 直链，确认清单直链与客户端一致后原地更新 JSON，再匿名读回并逐字节核对。更新说明可省略。

## 旧版客户端迁移

2.2.3 及更早版本仍向旧站检查更新。首次发布包含新地址的版本时，先按上面的步骤发布到 pan，再用旧站配置执行以下命令，让旧客户端也能收到这次升级。

```bat
go run publish.go -file .work/pan-release/shiguangschedule.json
```

该兼容步骤使用原有的顶层 `domain`、`email` 和 `password`（或 `RETIEHE_PASSWORD`）。旧站只需保留这份迁移清单。

## 本地配置

在未入库的 `publish.config.json` 中配置：

```json
{
  "cloudreve": {
    "base": "https://pan.dagongren.tech",
    "email": "pan 登录邮箱",
    "password": "pan 登录密码",
    "dir": ""
  }
}
```

`dir` 只设置 APK 上传目录，留空表示网盘根目录，也可指定已存在的相对目录。环境变量 `CLOUDREVE_PASSWORD` 优先于配置文件中的网盘密码。`publish.bat` 的所有模式都只需要网盘配置。不要提交实际凭据。
