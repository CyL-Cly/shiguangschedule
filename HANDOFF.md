# 广海教务统一认证与课表、考试交接

更新于 2026-11-22（Asia/Singapore）。基线为 `main` 上的 `56c7734cf6daf15a1d2d8d83e0d105a942eb99d9`。改动在本地工作树。

## Android 2.2.0 已发布

2026-11-22 已发布到应用内更新渠道，版本码 58。PFFM20 已从 2.1.26 通过应用内更新下载并安装 2.2.0，升级后仍可刷新 3 条考试记录。APK 由备用 Cloudreve 提供，线上清单及下载文件均已校验。[发布验证](artifacts/tasks/release-2.2.0/verification.md)

## 当前方案

- App 直接向 `authserver.gdou.edu.cn` 提交统一认证。验证码、指纹登记和学校要求的二次认证也走该域。
- 统一认证向 JW 的 `/sso/jziotlogin` 签发 CAS 服务票据后，先尝试在 `wfw.gdou.edu.cn` 的教务入口兑换。网关会话以其自身返回的 Cookie 和教务菜单为准。
- 网关兑换失败时，用统一认证会话申请新票据，再尝试 `jw.gdou.edu.cn` 校园网直连。课表或考试读取在网关失败时也会尝试直连一次。已有直连会话可复用，有效的统一认证会话可申请新票据。两个教务域名各自保留服务端签发的 Cookie。
- App 切换学号并保存新凭据时清除旧会话。已有会话与学号绑定，课表和考试请求使用经过校验的教务路由。

## 证据与验收状态

| 检查 | 结果 |
| --- | --- |
| 19:22 校园网直连 HAR | 第 3 条密码提交返回 `302`，认证域设置 `CASTGC`，回跳到 JW `/sso/jziotlogin?ticket=…`。第 6–10 条显示先设置 `/sso` 路径的 `JSESSIONID`，再经 `/ticketlogin` 设置 `/` 路径的教务会话，最终菜单返回 200。第 114、137 条分别返回 43 条课表记录和 3 条考试记录。 |
| wfw 真实票据兑换 | 探测只看到带票据的首跳返回 `302`，设置网关 Cookie 并指向不带票据的 SSO 地址。尚未走通同一网关会话的菜单、课表和考试。JW Cookie 直接用于 wfw 的对照返回 302。后续用已有统一认证会话申请新票据，服务端返回二次认证页，未取得可完成全链路验证的新票据。 |
| JVM 真实统一认证 | 使用与 19:22 HAR 一致的学校账号。密码提交进入官方二次认证，探针结果为 `NeedMfa`。该次未取得教务票据。 |
| 最新构建 | Android Host 96 项通过。JVM 报告 97 项无失败，其中真实探针无凭据时提前退出。Android Debug 和 `lintDebug` 通过。 |
| PFFM20 真机验收 | 20:09 通过二次认证，App 经校园网 `jw.gdou.edu.cn` 回退导入 43 门课，开学日期为 2026-08-31。「今日课表 → 考试日程」的 3 条考试课程名与直连 HAR 一致，刷新后仍显示这 3 条。 |

- [19:22 直连 HAR](/E:/sysDownloads/authserver.gdou.edu.cn_2026_11_22_19_22_28.har)
- [最新构建日志](artifacts/tasks/gdou-login-chain-20261122/run/final-cas-build.log) · [Debug APK](androidApp/build/outputs/apk/debug/shiguangschedule-v2.1.25-arm64-v8a-debug.apk)
- [网关复测记录](artifacts/tasks/gdou-login-chain-20261122/run/cas-gateway-hops.txt) · [最终版真机记录](artifacts/tasks/gdou-login-chain-20261122/run/final-cas-device.txt) · [JVM 真实探针日志](artifacts/tasks/gdou-login-chain-20261122/run/jvm-direct-auth-live.log) · [恢复前交接快照](artifacts/tasks/gdou-login-chain-20261122/state/handoff-before-resume.md)

## 二次认证界面

等待二次认证时隐藏「登录并导入」，显示「发送验证码」和「提交验证码并导入」。验证码错误或网络请求失败时保留二次认证界面。认证完成后恢复常规入口。新版已覆盖安装到 PFFM20。已确认认证后的界面显示常规入口，3 条考试记录在升级后仍可读取和刷新。本轮沿用已验证的学校会话。

[二次认证按钮修订构建日志](artifacts/tasks/gdou-login-chain-20261122/run/mfa-button-build.log)

## 尚未验证的路由

此次 PFFM20 真实数据由校园网直连提供。`wfw` 作为优先入口的实现已通过离线用例，尚未观察到经该入口完成的真实课表和考试查询。

在项目根目录运行离线验证和 Debug 构建。

```powershell
.\gradlew.bat :shared:testAndroidHostTest :shared:jvmTest :androidApp:assembleDebug :androidApp:lintDebug --console=plain
```

## 历史记录

以下各节对应统一认证路径修订前的构建与抓包。

### 早期观测与验证

下表记录 15:30 那轮测试。后续修订版的构建和真机结果见下文。

| 项目 | 结果 |
| --- | --- |
| Android Host | 81 项通过，含 7 项新回归 |
| JVM 离线 | 81 项通过，含 7 项新回归。Gradle 报告另计 1 项无凭据时提前退出的真实探针 |
| Android Debug、Release 和 `lintDebug` | 通过，生成 `2.1.25`、`versionCode=56`、`arm64-v8a` APK |
| Desktop `assemble` | 通过 |
| `compileKotlinIosArm64`、`compileKotlinIosSimulatorArm64` | 通过，范围为 shared Kotlin 编译 |
| ego-browser 原生表单 | 旧任务空间已不存在，未重放旧脚本。新空间实际提交后收到 200，无 `Location`，页面仍为统一认证登录，错误提示为空。观测空间已关闭 |
| JVM 真实登录 | `302` 教务挑战 → `200` CAS 表单 → `200` 验证码检查 → `200` 指纹登记 → `200` CAS 登录页。已观察到的全部出站请求都为 wfw，结果为 `auth=Failed`，未执行课程拉取 |
| Android 安装、冷启动及真实导入 | PFFM20 安装 `2.1.25`（56）成功，`MainActivity` 冷启动成功，进程崩溃缓冲区无该进程的崩溃记录。2026-11-22 15:30 实际提交，返回「统一认证返回登录页，未建立教务会话」，未拉取或导入课程 |

浏览器通过页面脚本提交的字段为 `username`、`password`、`captcha`、`_eventId`、`cllt`、`dllt`、`lt`、`execution`。已观察到 wfw 上同名 `JSESSIONID` 的 `/` 和 `/authserver` 两条 Cookie。浏览器自身也复现同样的认证结果，因此当前没有证据把失败归因于 Kotlin 的 Cookie 去重。独立 wfw-only 对照覆盖了教务、门户和网关嵌入目标的 service，仍回到 CAS 表单。无账号的空表单对照同样收到 200 和登录表单，未见字段错误或跳转。CAS 端未给出具体失败原因，无法确认是账号、认证服务还是代理前置环节。

- [最终构建日志](artifacts/tasks/gdou-login-chain-20261122/run/resume-final-build.log)
- [脱敏 JVM 真实请求记录](artifacts/tasks/gdou-login-chain-20261122/run/jvm-resume-live-hops.txt)
- [一键复核日志](artifacts/tasks/gdou-login-chain-20261122/run/verify-once-final.log)
- [PFFM20 真机结果](artifacts/tasks/gdou-login-chain-20261122/run/android-pffm20-20261122.txt)
- [Debug APK](androidApp/build/outputs/apk/debug/shiguangschedule-v2.1.25-arm64-v8a-debug.apk)

## Ego 教务入口实测

2026-11-22 用 Ego 从带尾斜杠的 `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn/` 进入。入口返回 `200` 和统一认证表单。验证码检查走 `/https://jw.gdou.edu.cn/authserver/checkNeedCaptcha.htl`，指纹登记走 `/https://jw.gdou.edu.cn/authserver/bfp/info`。原生表单提交到 wfw 根路径 `/authserver/login`，`service` 是教务 `/sso/jziotlogin`，`Referer` 保留带尾斜杠的入口地址。

首次提交返回 `429`，页面提示「登录请求过于频繁，请稍后再试」。等待约两分钟后复试一次，CAS 返回 `200` 和统一认证表单。错误提示为空，响应没有 `Location`，未建立教务会话，课表请求尚未触发。记录中的实际请求主机均为 `wfw.gdou.edu.cn`。

- [Ego 脱敏请求记录](artifacts/tasks/gdou-login-chain-20261122/run/ego-wfw-entry-20261122.json)

## Edge 已登录课表和考试实测

2026-11-22 在用户已登录的 Edge 会话中打开 wfw 根路径 `/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151&layout=default`，页面返回 `200` 并显示个人课表。浏览器随后经 wfw 嵌入路径 `/https://jw.gdou.edu.cn/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151` 发起 `POST`，表单为 `xnm=2026&xqm=3&kzlx=ck&xsdm=&kclbdm=&kclxdm=`，响应 `200`，`kbList` 有 43 条记录。页面同时发起课表节次相关的 `cxRsd` 和 `cxRjc` 请求，两条均返回 `200`。

[Edge 脱敏请求记录](artifacts/tasks/gdou-login-chain-20261122/run/edge-wfw-schedule-20261122.json)只保留请求元数据及响应结构。此轮复用了既有 Edge 会话，密码认证回跳仍待验证。

同一个 Edge 登录会话也打开了考试信息查询页。页面 `GET` 返回 `200`。两次 `POST` `/https://jw.gdou.edu.cn/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105` 都返回 `200`，每次响应都有 3 条考试记录。查询学年和学期与课表一致，分页参数为每页 15 条、第 1 页。[Edge 考试脱敏请求记录](artifacts/tasks/gdou-login-chain-20261122/run/edge-wfw-exam-20261122.json)

## 安卓课表与考试修复

2026-11-22，广海课表导入已使用 Edge 实测的 wfw 根课表入口、嵌入接口和实际页面 Referer。CAS 从带尾斜杠的教务入口开始。网关原位返回认证表单时，验证码检查和指纹登记使用实测的嵌入路径。CAS 返回 HTTP 429 时显示限流提示。

「今日课表」会用有效的 App 教务会话查询考试，显示课程、考试时间和考场，并提供刷新入口。考试按 Edge 实测的每页 15 条请求，支持 `totalResult`、`totalCount` 和 `totalPage` 分页字段。返回「今日课表」时会刷新考试，不会在后台重复提交密码。

Android Host 93 项通过，JVM 报告 94 项通过，其中 1 项无凭据时提前退出。Debug APK 构建和 `lintDebug` 均通过。[构建日志](artifacts/tasks/gdou-login-chain-20261122/run/android-data-fix-build.log) · [Lint 日志](artifacts/tasks/gdou-login-chain-20261122/run/android-data-fix-lint.log) · [Debug APK](androidApp/build/outputs/apk/debug/shiguangschedule-v2.1.25-arm64-v8a-debug.apk)

修订后真实 JVM 探针从指定入口走了 4 个 HTTP 请求。CAS 提交仍返回 `200`、无 `Location` 并显示登录表单，未建立教务会话。[脱敏探针记录](artifacts/tasks/gdou-login-chain-20261122/run/android-data-fix-live-hops.txt)

### PFFM20 修订版真机验证

2026-11-22 16:48:59（Asia/Singapore），ADB 已恢复连接，覆盖安装 `arm64-v8a` Debug APK。系统报告 `versionName=2.1.25`、`versionCode=56`，`MainActivity` 冷启动成功，用时 705 ms。

| 检查 | 真机结果 |
| --- | --- |
| 使用已有 App 配置登录并导入 | 16:52 的手动同步记录显示「统一认证返回登录页，未建立教务会话」，课表拉取和导入未执行 |
| 使用本次提供的凭据登录并导入 | 17:15 核对手机预填账号并填入本次提供的密码。提交后 App 提示「登录请求过于频繁，请稍后再试」 |
| 限流冷却后复测 | 17:19 再次提交，App 提示「统一认证返回登录页，未建立教务会话」。课表拉取和导入未执行 |
| 考试日程 | 「今日课表」显示考试日程和「教务会话已失效，请重新登录」。点击「刷新」后回到该状态 |
| 教务登录入口 | 从考试日程跳转至「广海阳江课表同步」，显示「登录并导入」 |
| 应用运行 | 应用仍在运行，当前进程的崩溃缓冲区未发现 `FATAL EXCEPTION` |

手机预填账号与本次提供的账号一致。工作站 `.env` 的账号不同，复跑真实 JVM 探针前应核对测试账号。真机限流后间隔超过 3 分钟复测一次，认证仍未完成。真实考试记录仍待应用成功建立教务会话后验收。[脱敏真机记录](artifacts/tasks/gdou-login-chain-20261122/run/android-pffm20-20261122.txt)

### 18:49 Reqable 登录抓包

2026-11-22 18:49:23–18:49:30（Asia/Singapore），Reqable 共记录 23 条 wfw 请求，响应均为 HTTP 200。第 4 条 `POST /authserver/login` 的 `service` 指向教务 `/sso/jziotlogin`，响应正文是统一认证表单，包含 `execution` 和 `pwdEncryptSalt`。该响应没有 `Location` 和 `Set-Cookie`。提交前的验证码检查返回 `isNeed=false`，表单错误提示区为空。

登录请求已经携带 `WFWSESSID` 和 `JSESSIONID`。该时间段的响应只设置了 `route`、`urlss` 和 `MULTIFACTOR_BROWSER_FINGERPRINT`。后续二维码接口返回的 token 用于生成二维码和查询状态，提交后的 12 次扫码状态轮询均返回 `0`。抓包中未发现 CAS `ticket`、访问令牌、教务 SSO 回跳、课表请求或考试请求。这次抓包复现了提交后停留在统一认证页的现象，未记录到教务授权凭证，认证失败的具体原因仍未知。

### 19:02 企业微信登录抓包

2026-11-22 19:02:33（Asia/Singapore），企业微信客户端首次请求 wfw 的教务入口，响应 `302`，设置 `WFWSESSID`、`urlss`、`urlss_jw`，并跳转到 `open.weixin.qq.com/connect/oauth2/authorize`。授权请求指定 `response_type=code`、`scope=snsapi_base`，回调目标为 wfw 的 `/qyid`。HAR 记录了发往授权页的跳转和回调请求。

`GET /qyid` 携带非空 `code`、与发起授权时一致的 `state`，以及入口发出的同一个 `WFWSESSID`。回调响应 `302` 到 `/https://jw.gdou.edu.cn/`，没有 `Set-Cookie`。随后用同一个 `WFWSESSID` 访问教务入口，入口 HTML 经页面脚本打开 `/xtgl/dl_loginForward.html`。后续教务响应设置 `ADCCookie-*`。

已确认进入含退出入口的教务移动首页，学生照片接口返回 JPEG，首页功能列表返回 10 项 JSON，含「个人课表查询」和「考试查询」入口。本段抓包范围止于首页加载。已有 Android 原生认证客户端使用 CAS 密码流程，当前 HTTP 请求校验只允许向 wfw 发请求，尚未接入企业微信授权。
