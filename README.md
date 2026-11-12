# AGH 管理器（纯原生 Android 应用）

用 Jetpack Compose 写的原生 App，直接调 AGH 自己的 `/control/*` REST 接口。
**不是 WebView 套壳**，每个页面都是真正的 Android 控件。

- 包名 `io.github.yz8023.aghmanager`，minSdk 24（Android 7.0+），targetSdk 37
- 产物 1.5 MB（R8 之后，单 dex）
- 需要 root，但**只用在两个地方**：读 AGH 端口、执行重启类操作。其余全走 HTTP

## UI 壳：ZeroUI

界面用的是 [Xocio/ZeroUI](https://github.com/Xocio/ZeroUI)（Apache-2.0）的 `kit` 模块，
它的卖点就是「一套代码、两种设计语言」：

- **Miuix**（小米 HyperOS 风：大圆角、毛玻璃、弹性滚动）
- **Material 3**（原生安卓风）

在 App 里「更多 → 外观」可随时切换，切完立刻生效，全 App 的控件/弹窗/导航栏都跟着换。

`kit/` 目录是从 ZeroUI 直接拷过来的（8389 行 Kotlin），只删掉了 `maven-publish`
和测试依赖，没有改动它的任何逻辑。

## 怎么套的 ZeroUI 壳

不是「用了一下它的几个组件」，而是把它的应用骨架原样搬过来：

| ZeroUI 原版 | 本 App |
|---|---|
| `AppRoot(welcomeCompleted, pageTransition)` | `AppRoot.kt` 的 `AghApp()`：没看过引导走 WelcomeScreen，看过进导航图 |
| `rememberNavController<AppRoute>(AppRoute.Main)` | `rememberNavController<Route>(Route.Main)` |
| `ZeroNavHost` + `page<T>(controller) { }` | 同样用法，8 个二级页（含预测性返回 + 转场动画） |
| `AppRoute : NavKey` 密封接口 + `@Serializable data object` | `ui/nav/Route.kt` 同样结构 |
| 二级页用 `ZeroPageFrame(title, onBack, bottomInset)` 包 | `AppRoot.kt` 里的 `SubPage()` |
| `WelcomeScreen` 横向分页 + 环境检查 + 底部按钮条 | `WelcomeScreen.kt`，检查项换成 root / 模块 / 端口 / 进程 / 接口 |
| `AnimatedContent` + `ZeroMotion.crossFade()` 切换 | 同样 |
| `MiuixIcons.*` 图标（156 个） | 导航栏、二级页入口、引导页全部用官方图标 |

`kit/` 下 8389 行 Kotlin **一行没改**（只删了 `maven-publish` 和测试依赖）。

## 工程结构

```
android/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml    # 版本都在这里，跟 ZeroUI 原版一致
├── gradle.properties            # 内存调优（小内存机器专用，见下）
├── build.sh                     # 一键构建（自动下载 JDK21 / SDK / Gradle）
├── kit/                         # ZeroUI 的 UI 壳（Apache-2.0，8389 行，未改）
└── app/src/main/kotlin/io/github/yz8023/aghmanager/
    ├── MainActivity.kt          # 唯一 Activity
    ├── ui/
    │   ├── AppRoot.kt           # ZeroNavHost 导航图 + 底部标签页 + 连接状态机
    │   ├── WelcomeScreen.kt     # 首次启动引导（欢迎/环境检查/完成三页）
    │   ├── UiStyleState.kt      # Miuix ↔ Material 3 的全局开关
    │   ├── nav/Route.kt         # NavKey 路由（照抄 ZeroUI 的 AppRoute）
    │   ├── Icons.kt             # 备用矢量图标（导航栏等处用的是 MiuixIcons）
    │   ├── Common.kt            # 统计卡片、柱状图、状态点等公共组件
    │   ├── ScreensA.kt          # 仪表盘、查询日志
    │   ├── ScreensB.kt          # 过滤规则、DNS 设置
    │   ├── ScreensC.kt          # DNS 重写、客户端
    │   └── ScreensD.kt          # 加密设置、系统运维、外观
    └── data/
        ├── AghApi.kt            # HTTP 客户端（HttpURLConnection + Basic 认证）
        ├── Model.kt             # 数据类与解析（org.json，全程 opt* 兜底）
        ├── Shell.kt             # root 操作（su）
        └── AghVm.kt             # ViewModel + 连接状态机 + 配置持久化
```

## 数据从哪来

| 来源 | 用途 | 需不需要 root |
|------|------|--------------|
| `GET/POST http://127.0.0.1:<端口>/control/*` | 所有业务功能 | 不需要 |
| `su -c cat /data/adb/agh/bin/AdGuardHome.yaml` | 取网页端口（模块每次开机随机换） | 需要 |
| `su -c iptables -t nat -S ADGUARD` | 取劫持端口，跟 DNS 端口比对 | 需要 |
| `su -c sh /data/adb/agh/scripts/restart.sh agh` | 重启 AGH / 代理 | 需要 |
| `su -c tail /data/adb/agh/agh.log` | 看日志 | 需要 |

鉴权用 HTTP Basic，账号密码默认 `root/root`，可在「更多 → 系统运维 → 连接设置」里改。

## 功能清单（按实际接口实现）

AGH 的接口列表是从**模块里那个二进制**里翻出来的，不是照抄上游文档 ——
上游 OpenAPI 里有的接口，这个魔改版不一定有。

| 栏目 | 用到的接口 |
|------|-----------|
| 仪表盘 | `/control/status`、`/control/stats`、`/control/protection` |
| 查询日志 | `/control/querylog`、`/control/querylog_clear`、`/control/querylog/config[update]` |
| 过滤规则 | `/control/filtering/status|config|add_url|remove_url|set_url|set_rules|refresh|check_host`、`/control/safebrowsing/*`、`/control/parental/*`、`/control/stats/config[update]`、`/control/stats_reset` |
| DNS 设置 | `/control/dns_info`、`/control/dns_config`、`/control/test_upstream_dns`、`/control/cache_clear` |
| DNS 重写 | `/control/rewrite/list|add|delete|update` |
| 客户端 | `/control/clients`、`/control/clients/add|delete|update` |
| 加密设置 | `/control/tls/status`、`/control/tls/configure` |
| 系统运维 | `/control/access/list|set` + 上面那些 shell 操作 |

### 这个版本的 AGH 没有的功能

直接对二进制做过字节级查找，**下面这几个接口不存在**，所以 App 里没有对应栏目：

- **DHCP 服务端**（`/control/dhcp/*` 全系列）
- **拦截服务**（`/control/blocked_services/*`）
- **安全搜索**（`/control/safesearch/*`）

另外，老教程里常见的 `/control/set_upstreams_config` 也**不存在**，
本 App 用的是新名 `/control/dns_config`；上游测速接口叫 `/control/test_upstream`，
这个版本是 `/control/test_upstream_dns`。

## 编译

### 本地一键编译

```bash
cd android && ./build.sh          # debug 包
cd android && ./build.sh release  # release 包（R8 瘦身，需要更多内存）
```

不需要 Android Studio。首次运行会自动下载约 1.5 GB 的东西
（JDK 21、Android SDK platform 37、build-tools 37、Gradle 9.4.1、依赖库），
全部放在 `~/.cache/agh-build`，不污染项目目录。

> **版本是硬要求，不能随便降**：AGP 9.2.1 要求 Gradle ≥ 9.4.1；
> Kotlin 2.4 / Miuix 0.9.4 要求 JDK 21；compileSdk 37 需要 `platforms;android-37`。

### 内存不够怎么办

`gradle.properties` 里的参数是给 **2 GB 内存**的小机器调的：

```properties
org.gradle.jvmargs=-Xmx820m -XX:MaxMetaspaceSize=320m -XX:+UseSerialGC -XX:TieredStopAtLevel=1
org.gradle.workers.max=1
```

在 2 GB 的机器上还会遇到两个坑，本工程已经规避：

1. **`:app:mergeExtDexDebug` 被 OOM kill** —— Compose 依赖太大，
   把堆压到 820m + 单 worker 才过得去
2. **`:kit:lintVitalAnalyzeRelease` OOM（Metaspace）** —— lint 分析 Kotlin 很吃内存，
   在 `app/build.gradle.kts` 里关掉了 `checkReleaseBuilds`。lint 不影响 APK 产物，
   你本地内存够的话可以把那段删掉

### 签名

`assembleRelease` 出来的是未签名包，需要自己签：

```bash
keytool -genkeypair -keystore agh.keystore -alias agh -storetype JKS \
        -keyalg RSA -keysize 2048 -validity 10950
zipalign -f -p 4 app-release-unsigned.apk aligned.apk
apksigner sign --ks agh.keystore --ks-key-alias agh aligned.apk
apksigner verify aligned.apk
```

> 注意：不能用 JDK 21 默认生成的 **PKCS12** 密钥库，`apksigner` 读不了
> （报 `Mac.getInstance` 的错）。用 `-storetype JKS`。

## 重启 AGH 为什么会断网（已修）

v2.0 里点「重启 AGH」会把手机搞到只能重启，根因有两个，都在 `Shell.kt`：

1. **用 `su()` 同步执行了 `restart.sh`**。它内部会 `nsenter ... &` 拉起 AGH，
   AGH 继承了 su 的 stdout 管道，管道不关 → 读输出的线程一直阻塞 → 超时后
   `destroyForcibly()` 把整个进程组连同刚拉起来的 AGH 一起杀掉。
   此时 iptables 的 53 端口劫持还挂着，所有 DNS 都被送到一个死端口 → 彻底断网。
2. **兜底启动命令写错了**。我原来用的是 `nsenter -t 1 -m`，而模块 20261111 的
   iptables 是按「uid 0 gid 9000 放行」写的，必须是 `nsenter -G 9000 -t 1`。
   少了 `-G 9000`，AGH 自己的 DNS 查询会被劫持回它自己 → DNS 自噬。

现在改成：

- 所有可能拉起后台进程的命令走 `detached()`：stdin/stdout/stderr 全重定向 + 末尾 `&`，
  su 立刻返回，**绝不 destroyForcibly**
- 启动命令与 `service.sh` / `restart.sh` 逐字一致（含 `-G 9000` 和那三个参数）
- 重启后轮询最多 30 秒确认进程真的起来了，起不来就明确报错并提示用「紧急恢复网络」
- 端口解析表达式照抄模块 `action.sh` / `restart.sh` 里验证过的写法

## 排错

| 现象 | 原因 / 解决办法 |
|------|----------------|
| 打开显示「没有 root」 | 首次启动的 root 授权弹窗被拒了；到 Magisk/KSU 里给这个 App 放权 |
| 显示「没装模块」 | `/data/adb/modules/AdGuardHome` 不存在；先刷 `modules/` 下的模块 |
| 显示「AGH 没在跑」 | 读不到 yaml 里的 `http.address`；点「尝试启动 AGH」，不行就去看日志 |
| 某页显示「这个版本的 AGH 没有该功能（HTTP 404）」 | 这个二进制确实没编译该功能，不是 App 的 bug |
| 仪表盘顶部红了：端口不一致 | DNS 监听端口和 iptables 劫持端口对不上，这是断网主因；去系统运维点「重启 AGH」 |
| 改了密码连不上 | 更多 → 系统运维 → 连接设置，把新密码填进去保存 |
| 点了重启之后整个手机上不了网 | 别重启手机：更多 → 系统运维 → 断网急救 → 紧急恢复网络，网络立刻回来 |
| 紧急恢复之后想要过滤回来 | 同页面点「重新应用规则」，或点「重启 AGH」 |
| 想知道到底哪里不对 | 更多 → 系统运维 → 生成自检报告，复制出来发给我 |
| 想重新看引导页 | 清除 App 数据，或卸载重装 |
