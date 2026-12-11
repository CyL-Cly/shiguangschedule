# Android APK 发布到 pan

先用 Gradle 构建 `:androidApp:assembleRelease`，然后在仓库根目录运行（需要 Go）：

```bat
publish.bat -dry-run
publish.bat
```

- `-dry-run` 只检查配置、Gradle 版本和构建目录里的 APK，打印大小和 SHA-256；不访问网络。
- `publish.bat` 只把 APK 上传到 `https://pan.dagongren.tech`。不上传到 GitHub 或备用网盘，也不改线上更新清单。公网直链必须指向 pan；若 pan 重定向到自己的 139 存储，脚本只跟随受信的存储域名。完整下载的大小、SHA-256 均须匹配；通过后才会写 `.work/pan-release/shiguangschedule.json`。
- `build.bat release` 在成功构建后调用同一发布脚本，默认也只上传 APK。
- 需要让 App 内更新指向 pan 时，显式运行 `publish.bat -update-manifest`。APK 仍只放在 pan；更新站仅接收 JSON。已有同一构建的本地清单时，会重新校验其中的 pan 直链并复用，不必再次上传。可附加 `-notes "更新说明"`。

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

`dir` 为空表示网盘根目录，也可指定已存在的相对目录。可用环境变量 `CLOUDREVE_PASSWORD` 提供网盘密码（优先于配置文件）。仅在使用 `-update-manifest` 时需要额外设置顶层 `domain` 为 `refree.rth1.xyz`，并配置顶层 `email` 和 `password`（或 `RETIEHE_PASSWORD`）。不要提交实际凭据。
