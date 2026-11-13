# AGH 管理器（纯原生 Android 应用）

> 这个仓库**只放 App 本身**（`app/` 业务代码 + `kit/` UI 壳）。
> 刷机模块、手机端脚本、文档那些不在这儿。

- 仓库：<https://github.com/yz8023/AGH-Manager>
- 安装包：见 [Releases](https://github.com/yz8023/AGH-Manager/releases)

用 Jetpack Compose 写的原生 App，直接调 AGH 自己的 `/control/*` REST 接口。
默认**不是 WebView 套壳**，每个页面都是真正的 Android 控件。

- 包名 `io.github.yz8023.aghmanager`，minSdk 24（Android 7.0+），targetSdk 37
- 产物 **2.14 MB**（R8 之后，单 dex）
- 需要 root，但**只用在两个地方**：读 AGH 端口、执行重启类操作。其余全走 HTTP
- v2.3 起启动走「快路径」：先用上次记住的端口直接发一个 HTTP，命中就**完全不用拉起 root**
- v2.6 起**启动页面可选**：原生界面（默认）／网页版（WebView 原样加载 AGH 网页端）

## 启动页面：原生 / 网页版（v2.6）

「管理 → 启动页面」两个选项，用 Segmented 控件切换：

| 选项 | 是什么 |
|------|--------|
| **原生界面**（默认） | 现在这套 Compose 界面，控件直连 AGH 接口 |
| **网页版** | AGH 自带的网页端，WebView 原样加载 |

### 网页版的四条硬规矩

需求原话是「直接套网页，不需要进行其他的样式」，所以：

1. **不注入任何 CSS / JS，不改 DOM** —— 看到的完全是 AGH 自己的页面。
2. **只放行本机**：`shouldOverrideUrlLoading` 里只有 `127.0.0.1` / `localhost`
   留在 WebView，其余全部交系统浏览器。
3. **鉴权走两条路**：初始请求带 `Authorization: Basic base64(user:pass)`；
   AGH 若回 401，再由 `onReceivedHttpAuthRequest` → `handler.proceed(user, pass)` 应答。
4. **唯一的「外来物」是右下角一颗「切回原生」小胶囊**。没有它进去就出不来 ——
   返回键在网页里是后退，退到首页也还在网页里。

返回键逻辑（`BackHandler`）：`canGoBack()` 为真就网页后退，退到头了才 `onExit()` 回原生。

### 为什么网页版要放在导航图外面

`AppRoot.kt` 里 WebView 那一支是**直接全屏渲染**的，没走 `ZeroNavHost`：

```kotlin
StartPage.Web -> WebScreen(onSwitchToNative = { ... })   // 不在导航图里
```

导航转场会把页面包进 `graphicsLayer`，WebView 在里面容易出现黑屏、
内容模糊、触摸坐标偏移。放外面就没这些事，而且切换是瞬时的，不会有转场动画。

### 改动清单

| 文件 | 改了什么 |
|---|---|
| `feature/web/WebScreen.kt`（新增） | `WebScreen` / `AghWebView` / `WebLoadingCard` |
| `data/AghVm.kt` | 新增 `webUrl` StateFlow；`Prefs.startPage` 字段 + `StartPage` 枚举 |
| `AppRoot.kt` | 按 `Prefs.startPage` 分流，网页版放在导航图外 |
| `MainScreen.kt` / `ToolsScreen.kt` | 透传 `onOpenWeb`；管理页新增「启动页面」卡 |

## 安装包是怎么瘦下来的（v2.6）

**2,724,367 B → 2,247,816 B，-17.5%。**

先把 v2.5.0 的包拆开量了一遍（未压缩 4.78 MB），一眼就能看到钱花在哪：

| 类别 | v2.5.0 | 判断 |
|---|---|---|
| `classes.dex` | 4145 KB | 主体，只能靠 R8 |
| `resources.arsc` | 361 KB | **异常大** —— 全是没用的语言 |
| `res/` | 196 KB | 其中 `glass_preview.jpg` 一张图就 188 KB |
| `META-INF` | 83 KB | 法律文本 + kotlin 元数据 |
| `lib/` | 36 KB | 4 个 ABI 的 `libandroidx.graphics.path.so`，动不了 |

按「先捡零风险的大块」的顺序下手：

| 做法 | 位置 | 省下 |
|---|---|---|
| `glass_preview.jpg` 1080×810 → **webp** 720×540（quality 72） | `res/drawable/` | 188 KB → 42 KB（**-146 KB**） |
| `resourceConfigurations += listOf("zh", "zh-rCN")` | `app/build.gradle.kts` | material3 / miuix 自带七八十种语言的字符串全在 arsc 里白占地方，**arsc 361 KB → 62 KB** |
| `packaging.resources.excludes` 剔 `/kotlin/**`、`META-INF` 的 LICENSE / NOTICE、`/*.md` 等 | `app/build.gradle.kts` | ~110 KB |
| `compose.ui.tooling.preview` 由 `implementation` 改 `debugImplementation` | `app/build.gradle.kts` | 只是给预览用的，不该进 release |
| `android.enableR8.fullMode=true` | `gradle.properties` | **dex 5038 KB → 4180 KB（-858 KB）** |

瘦身前后（未压缩）：

```
classes.dex      4145 KB → 4180 KB   （新增网页版代码，净增 35 KB）
resources.arsc    361 KB →   62 KB
res/              196 KB →   50 KB
META-INF           83 KB →   20 KB
─────────────────────────────────────
合计             4.78 MB → 4.35 MB
```

### ⚠️ R8 full mode 会撑爆 Gradle daemon

这条单独拎出来，因为它**不是省体积的开关，是会在小内存机器上把构建搞挂的开关**。

full mode 比兼容模式多内联、多合并类，峰值内存明显更高。在 2 GB 的机器上
（就是本仓库的构建沙箱）它跑不完，报的是：

```
FAILURE: Build failed with an exception.
* What went wrong:
Gradle build daemon disappeared unexpectedly (it may have been killed or may have crashed)
```

看 `daemon-*.out.log` 会看到真正的原因 —— `The Daemon will expire after the build
after running out of JVM Metaspace`，也就是 **Metaspace OOM**，不是堆 OOM，
所以光加 `-Xmx` 没用。现在 `gradle.properties` 里是配套一起调的：

```
org.gradle.jvmargs=-Xmx1000m -XX:MaxMetaspaceSize=640m -XX:+UseSerialGC ...
android.enableR8.fullMode=true
```

**两个必须一起改**。如果你在本机构建时遇到 daemon 消失，优先怀疑 full mode，
要么把 `MaxMetaspaceSize` 放到 640m 以上，要么直接把 full mode 关掉
（关掉的话 dex 会回到 5038 KB，包会变成 2.58 MB，仍然比 v2.5.0 小一点）。

### 顺带：一个 AGP 的弃用告警

`resourceConfigurations` 在 AGP 9 里已经标了 deprecated：

```
w: 'val resourceConfigurations: MutableSet<String>' is deprecated.
   For language resource configurations in applications, use androidResources.localeFilters.
```

现在还能用，等 AGP 真把它移除时，改成 `androidResources { localeFilters += ... }` 即可。

## 「点一下就卡死」是怎么修的（v2.5）

现象：点「更新过滤规则」之类的按钮，整个页面立刻不动了，所有操作都点不了。

根因是三件事叠在一起：

1. `/control/filtering/refresh` 这类接口，AGH 要**同步下载并重建所有订阅的规则**，
   几十秒才返回是常态。之前是老老实实等它返回。
2. 操作期间 `AghVm._busy = true`，而各页面的按钮 `enabled` 都挂在它上面，
   下拉刷新也在转 —— 于是整页看着就像死机。
3. `busy` 是个布尔：两个操作叠在一起时，先结束的那个把它置回 false；
   异常和取消路径也可能漏掉复位，转圈就永远停不下来。

改法（`data/AghVm.kt`）：

| 改动 | 说明 |
|---|---|
| `busy` 改并发计数 | `AtomicInteger` 驱动，归零才 false；`finally` 里一定减回去 |
| 每个操作带硬超时 | `withTimeout`，默认 15 秒；超时给一句「AGH 还在后台忙，别急着重复点」 |
| 慢接口 `actDetached` | 只给 3 秒让它起步，超了就告诉用户「已在后台运行」，剩下的等待丢给后台协程，UI 立刻恢复 |
| `setFilterEnabled` 给 20 秒 | AGH 会同步重建规则引擎，订阅多时也慢，但不能无限等 |

## 日志里三种操作的区别（v2.5）

| 操作 | 对自定义规则做的事 |
|---|---|
| 拦截 | 去掉 `@@||d^`，加上 `||d^` |
| 撤销拦截 | **只**去掉 `||d^`，不加白名单 |
| 加入白名单 | 去掉 `||d^`，再加上 `@@||d^`（先撤销，再放行） |

「撤销拦截」和「加入白名单」不一样：前者只是不再拦，域名该怎么解析还怎么解析；
后者是显式放行，优先级高于其它黑名单规则。UI 上按当前状态给按钮 ——
已拦截的给「撤销拦截 / 加入白名单」，没拦的给「拦截」，已在白名单里的再给「移出白名单」。

## 动效与可视化（v2.5）

新增 `feature/agh/Motion.kt` 和重写的 `feature/agh/Charts.kt`：

- **入场动效**：列表项淡入 + 上移、按顺序错开（只做前 12 项，长列表滚到后面还在弹会很烦）
- **图表动画**：环形图从 0 扫到目标角度；柱状图从底部长起来且逐根错开；横条从 0 拉到目标宽度
- **数字滚动**：统计数字从 0 滚到最终值，大数字自动缩写成 1.2k / 3.4M
- **状态卡渐变 + 迷你趋势线**：顶部大卡加了主题色渐变和一条 DNS 查询的 sparkline
- **骨架屏**：数据没到时显示微光扫过的占位块，比干转圈更能说明「这里马上有内容」
- **状态胶囊**：日志详情里的拦截 / 放行 / 白名单用小色块标出来
- 全部尊重 `LocalReducedMotion` —— 系统关了动画就一律直出

## 信息架构（v2.4 重排：照 AGH 网页端侧边栏）

之前四个标签页是平铺的，AGH 网页端左边那排侧边栏功能大部分没做，做了的也没分组。
v2.4 按网页端的结构重排：

```
概览   状态 / 拦截率环形图 / 24h 查询趋势柱图 / 数字格子 / 拦截·查询·客户端横条榜 / 端口告警
过滤   防护 · 安全 · DNS 黑名单（增删+开关）· DNS 白名单（增删+开关）· 自定义过滤规则 · 拦截服务
日志   全部 / 已拦截 / 已放行 筛选 → 点某条 → 详情抽屉（完整字段 + 拦截/放行）
管理   ├ 常规设置   防护 / 查询日志开关 / 清空日志 / 重置统计 / 清缓存 / 更新规则
       ├ DNS 设置   上游 DNS · Bootstrap · 上游模式 · 拦截模式 · 限速 · 缓存 · EDNS · DNSSEC
       ├ 客户端     /control/clients 增删
       ├ DNS 重写   /control/rewrite/list 增删
       ├ 访问控制   /control/access/list + set
       ├ 加密设置   /control/tls/status（只读）
       ├ 运维急救   重启 AGH / 重启代理 / 紧急恢复网络 / 重新应用 iptables / 自检
       ├ 接口凭据   账号 / 密码 / 端口覆盖
       └ 应用设置   ZeroUI 原版（主题 / 语言 / 导航栏 / 背景 / 关于 / 许可 / 贡献者）
```

接口清单是从模块里的 AGH 二进制上 `strings` 出来逐个核对的，只做真实存在的端点。

**这个二进制没有编译**：DHCP 服务端、拦截服务（blocked_services）、安全搜索。
`/control/dhcp/*` 和 `/control/blocked_services/*` 在二进制里一个字节都搜不到，
所以 App 里没有这几栏 —— 不是漏做。过滤页的「拦截服务」分组里写明了这一点。

### 一个判断「有没有被拦截」的坑

AGH 的 `reason` 字段里，拦截原因一律以 `Filtered` 开头（`FilteredBlackList` /
`FilteredSafeBrowsing` / `FilteredParental` / `FilteredInvalid` …），
放行原因一律以 `NotFiltered` 开头（`NotFilteredNotFound` / `NotFilteredWhiteList` /
`NotFilteredError` …）。

所以**不能**写 `reason.contains("Filtered")` —— `NotFilteredNotFound` 里就含
"Filtered"，每一条都会被判成已拦截，日志页一整屏全是「已拦截」。
正确写法是 `reason.startsWith("Filtered")`（见 `data/Model.kt` 的 `QueryLogEntry.blocked`）。

同样的坑在 `/control/dns_config` 上还有个：它是**全量覆盖**接口，不是打补丁，
请求里没带的字段会被清成零值。所以 `DnsSettingsPage` 一定是在当前 `DnsInfo` 上
改一个字段再整体回写。

## 启动为什么快了（v2.3）

v2.2 及之前，一次 `detect()` 要串行跑：

```
su hasRoot → su moduleInstalled → su detectWebPort → su detectDnsPort → su detectHijackPort
→ HTTP /control/status
→ HTTP /control/stats → HTTP safebrowsing → HTTP parental → HTTP filtering → HTTP querylog
```

每个 `su` 都要新起一个 root shell（真机上一趟 100~500ms），5 个就是 0.5~2.5 秒，
后面 5 个 HTTP 又是串行的 5 个来回。改完是这样：

| 改动 | 改前 | 改后 |
|---|---|---|
| 环境探测 | 5 次 `su`，每次一个新 root 进程 | **1 次 `su`**：`Shell.probeAll()` 一条 shell 脚本把 root / 模块 / 网页端口 / DNS 端口 / 劫持端口 / 进程状态全取回来，按 `键=值` 逐行解析 |
| 首屏 | 必须等 root 探测完 | **快路径**：拿 `Prefs.lastPort` 直接打一枪 `/control/status`，命中就几十毫秒出首屏 |
| 探测没命中时 | 阻塞首屏 | 只有这时才走 root，且只跑一次 `probeAll()` |
| 首屏之后的刷新 | — | `verifyInBackground()` 后台补一次探测，把 DNS / 劫持端口刷成真值；发现端口换了就**静默切过去**，不打断用户 |
| 数据加载 | 4 个 HTTP 串行 | `coroutineScope { async(Dispatchers.IO) { … } × 4 }` 并发，总耗时≈最慢的那一个 |
| `restartAgh` 轮询 | Kotlin 侧 30 × `Thread.sleep(1000)` + 每次一个新 `su` | 等待循环整个放进**一个** root shell，进程一起来立刻返回 |

顺带修掉一个更要命的 bug：**导航框架给每个页面单独的 `ViewModelStoreOwner`**，
导致 `MainActivity` 里 `startOnce()` 探测的是一份 `AghVm`，四个标签页用的是另一份 ——
表现就是首页连上了、过滤页和日志页一直是空的（过滤页还会一直挂一张「连接失败」卡）。
`core/AppContainer.kt` 的 `appViewModel()` 现在把 ViewModel 统一钉在 **Activity** 作用域上，
全 App 只有一份 `AghVm`。

另外 `Conn` 加了 `failed` 属性：只有 `NO_ROOT / NO_MODULE / NO_PORT / ERR` 才算失败。
之前 `conn != Conn.OK` 会在 `INIT` 和 `DETECTING` 阶段就弹「连接失败」，
现在探测中不再误报。

## UI 壳：ZeroUI（整个应用模块直接 fork）

界面用的是 [Xocio/ZeroUI](https://github.com/Xocio/ZeroUI)（Apache-2.0）。

**这一版不是「用了它的几个组件」，而是把它的 `app` 模块整个搬过来当骨架，
只替换页面里的业务内容。** 之前自己搭的 `Scaffold + TopAppBar + ZeroNavigationBar`
那套已经全部删掉了 —— 那套的导航栏是浮在内容之上的固定 16dp 占位，
正是「内容被导航栏遮住、显示不全」的根因。

ZeroUI 的做法是：`MainScreen` 用 `BoxWithConstraints` 分四种布局
（侧边导航栏 / Material 3 / 液态玻璃 / 默认），**每一种都把自己算出的底部占位
`bottomPadding` 作为参数传给页面**，页面再交给 `ZeroPageFrame(bottomInset = …)`。
本 App 原样照抄这个契约，所以不管导航栏是悬浮、停靠还是变成侧边栏，内容都不会被压住。

`kit/` 目录（ZeroUI 的组件库，8389 行）**一行没改**，只删了 `maven-publish` 和测试依赖。

## 怎么套的 ZeroUI 壳

| ZeroUI 原版 | 本 App（同一套代码结构，只换内容） |
|---|---|
| `ZeroApp` → `AppContainer` → `MainActivity` | 同一条依赖链，`AppContainer` 里加了 `AghVm` |
| `AppRoot(welcomeCompleted, pageTransition)` + `AnimatedContent(ZeroMotion.crossFade())` | 原样；没看过引导走欢迎页，看过进导航图 |
| `ZeroNavHost` + `page<AppRoute.X>(controller)` + `pushUnique` | 原样，10 个二级页（含预测性返回 + 转场动画） |
| `AppRoute : NavKey` 的 `@Serializable` 密封接口 | 原样，`navigation/AppRoute.kt` |
| 二级页用 `ZeroPageFrame(title, onBack, bottomInset, snackbarHost)` 包 | 原样，`AppRoot.kt` 里的 `SettingsPage()` |
| `MainScreen` 把 `bottomPadding` 传给每个标签页 | 原样，四个标签页都收到底部占位 |
| `WelcomeScreen` 横向分页 + 检查项 + 底部按钮条 | 原样，检查项换成 root / 模块 / 端口 / 接口 |
| `ThemeSettingsPage`、`AppSettingsScreen` 等整页 | 原样保留，这就是「外观 / 应用设置」的来源 |
| `SettingIcons`（带色块的图标） | 原样，保证设置页配色统一 |
| `MiuixIcons.*` 官方图标（156 个） | 导航栏、操作行、引导页全部用官方图标 |

### 配色怎么保证一致

自己写的组件一律只用 `ZeroTheme.colors.*` 这 12 个语义色
（`page / card / content / contentMuted / accent / onAccent / accentContainer /
onAccentContainer / outline / danger / onDanger / success`）。

这层是 ZeroUI 在 Miuix 和 Material 3 **两套配色之上做的统一映射**，
所以切换界面风格时颜色会整体跟着变，不会出现两套调色板混着用。
界面里没有硬编码色值。

## 工程结构

```
android/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml    # 版本都在这里，跟 ZeroUI 原版一致
├── gradle.properties            # 内存调优（小内存机器专用，见下）
├── build.sh                     # 一键构建（自动下载 JDK21 / SDK / Gradle）
├── kit/                         # ZeroUI 的组件库（Apache-2.0，8389 行，未改）
└── app/src/main/kotlin/io/github/yz8023/aghmanager/
    ├── ZeroApp.kt               # Application，持有 AppContainer
    ├── MainActivity.kt          # 唯一 Activity，ZeroTheme + AppRoot
    ├── AppRoot.kt               # 导航图（照抄 ZeroUI）
    ├── core/AppContainer.kt     # 依赖容器 + appViewModel
    ├── navigation/AppRoute.kt   # NavKey 路由（照抄 ZeroUI）
    ├── data/
    │   ├── AghApi.kt            # HTTP 客户端（HttpURLConnection + Basic 认证）
    │   ├── Model.kt             # 数据类与解析（org.json，全程 opt* 兜底）
    │   ├── Shell.kt             # root 操作（su）
    │   ├── AghVm.kt             # ViewModel：连接状态机 + 业务动作
    │   ├── SettingsRepository.kt  # ZeroUI 的外观设置持久化
    │   └── AppServices.kt       # ZeroUI 的语言 / 桌面图标 / 崩溃日志
    ├── feature/
    │   ├── main/MainScreen.kt   # 底部导航（照抄 ZeroUI，四种布局分支）
    │   ├── main/MainTabs.kt     # 四个标签页：概览 / 过滤 / 日志 / 设置
    │   ├── home/HomeScreen.kt   # 概览：状态卡、快捷操作、统计、端口告警
    │   ├── filter/FilterScreen.kt  # 过滤：防护、安全浏览、家长控制、订阅列表
    │   ├── logs/LogsScreen.kt   # 日志：查询日志 / 运行日志
    │   ├── tools/ToolsScreen.kt # 设置：服务控制、网络急救、接口凭据
    │   ├── agh/AghCommon.kt     # 通用组件（统一走 ZeroTheme.colors）
    │   ├── web/WebScreen.kt     # v2.6 网页版（WebView 原样加载，零样式注入）
    │   ├── welcome/             # 引导页（照抄 ZeroUI 的分页与动效）
    │   └── settings/            # 主题 / 应用设置 / 关于（ZeroUI 原版页面）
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

四个底部标签页：

| 标签页 | 内容 | 用到的接口 |
|--------|------|-----------|
| 概览 | 运行状态、版本、DNS 监听地址、四格统计、拦截最多的域名、端口不一致告警 | `/control/status`、`/control/stats` |
| 过滤 | 防护总开关、安全浏览、家长控制、订阅列表开关、更新规则 | `/control/protection`、`/control/safebrowsing/{status,enable,disable}`、`/control/parental/{status,enable,disable}`、`/control/filtering/{status,set_url}`、`/control/filtering/refresh` |
| 日志 | 查询日志（域名 / 客户端 / 命中规则 / 放行或拦截）、运行日志、环境自检 | `/control/querylog?limit=N`、`/control/stats_reset`、`su -c tail` |
| 设置 | 重启 AGH / 重启代理 / 更新规则 / 清缓存 / 重置统计、断网急救、接口凭据 | `/control/cache_clear`、`/control/stats_reset` + shell 操作 |

「设置」页还有 **启动页面**（原生 / 网页版，见上）和 **接口凭据** 两张卡，
底部有入口进 **应用设置**（主题、语言、导航栏、主页背景、关于、开源许可、
贡献者）—— 这些是 ZeroUI 原版页面，原样保留。

AGH 的接口列表是从**模块里那个二进制**里翻出来的，不是照抄上游文档 ——
上游 OpenAPI 里有的接口，这个魔改版不一定有。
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

## 一个容易踩的坑：shell 命令里的反斜杠

`Shell.kt` 里那些解析命令，是在 **Kotlin 字符串 → `su -c` → sh → sed** 这条链路上跑的，
每过一层就少一层转义。照抄模块 `action.sh` 的表达式时很容易多写一层。

实测（GNU sed，Android 上是 toybox sed 但结论一样）：

| 实际发给 sed 的写法 | 结果 |
|---|---|
| `s/...address: 127\\.0\\.0\\.1:\\([0-9]*\\).*/\\1/p` | **匹配不到**，端口恒为 0 |
| `s/...address: 127\.0\.0\.1:\([0-9]*\).*/\1/p` | 正常匹配 |

`\\.` 在 sed 里是「转义后的反斜杠 + 任意字符」，而 yaml 里是 `127.0.0.1`，
没有反斜杠，所以永远匹配不上。这就是 v2.2.1 及之前「找不到端口」的根因 ——
而且从 v2.0 起就一直存在。

**现在的做法是让 shell 命令里一个反斜杠都不出现**，改用
「先定位到段，再取最后一个冒号后面的数字，最后用 `sed 's/[^0-9]//g'` 清掉非数字」：

```sh
# 网页端口
sed -n '/^http:/,/^[^[:space:]]/p' $YAML | grep -m1 'address:' | sed 's/.*://' | sed 's/[^0-9]//g'
# DNS 端口
sed -n '/^dns:/,/^[^[:space:]]/p'  $YAML | grep -m1 -E '^[[:space:]]*port:' | sed 's/.*:[[:space:]]*//' | sed 's/[^0-9]//g'
```

这样既不依赖 sed 对 BRE 分组的实现差异（Android 是 toybox sed），也不用数反斜杠。

同样的坑还有 `aghRunning()`：之前写成 `"$p/cmdline"` 多带一层转义，
实际发出去的是**字面引号**，文件名变成 `"$p/cmdline"`，必然打不开，
于是这个函数恒为 false —— 界面上永远显示「AGH 没在跑」。

改之前可以先在评论区/沙箱里把命令原样跑一遍验证，别只看代码觉得对。

## 一个容易踩的坑：明文 HTTP

AGH 的管理接口是 `http://127.0.0.1:<端口>/control/*`，**明文**。

从 Android 9（API 28）开始，`targetSdk >= 28` 的应用**默认禁止明文 HTTP**。
本项目 `targetSdk = 37`，所以 `AndroidManifest.xml` 里必须有这一行：

```xml
<application
    ...
    android:usesCleartextTraffic="true">
```

少了它，`/control/*` 的每一个请求都会被系统在框架层拦掉，
App 的表现就是「连接不到 / 读不到状态」，而 root、模块、端口探测全都正常 ——
很容易误判成 AGH 没起来。

v2.2.0 把 app 模块整个换成 ZeroUI 的时候，这份清单是 ZeroUI 的，
没有这个属性，于是所有请求都失败。v2.2.1 修回来了。

更严格的做法是加一个只对 localhost 放行的网络安全配置：

```xml
<!-- res/xml/network_security_config.xml -->
<network-security-config>
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="false">127.0.0.1</domain>
        <domain includeSubdomains="false">localhost</domain>
    </domain-config>
</network-security-config>
```

配 `android:networkSecurityConfig="@xml/network_security_config"` 即可，
App 只跟本机通信，这样更干净。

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
| 提示「读不到网页端口」，下面跟着一段 yaml | 新版会把 yaml 的 http: 段原样打出来，看它有没有 address 行；没有就是 yaml 结构变了 |
| 连不上，但 root / 模块 / 端口探测都正常 | 八成是 `AndroidManifest.xml` 少了 `android:usesCleartextTraffic="true"`，系统把明文 HTTP 拦了 |
| 打开显示「没有 root」 | 首次启动的 root 授权弹窗被拒了；到 Magisk/KSU 里给这个 App 放权 |
| 显示「没装模块」 | `/data/adb/modules/AdGuardHome` 不存在；先刷 `modules/` 下的模块 |
| 显示「AGH 没在跑」 | 读不到 yaml 里的 `http.address`；点「尝试启动 AGH」，不行就去看日志 |
| 某页显示「这个版本的 AGH 没有该功能（HTTP 404）」 | 这个二进制确实没编译该功能，不是 App 的 bug |
| 概览页出现红色「端口不一致」卡片 | DNS 监听端口和 iptables 劫持端口对不上，这是断网主因；卡片上直接有「重新应用 iptables 规则」按钮 |
| 改了密码连不上 | 设置 → 管理接口，改完点「保存并重新连接」 |
| 点了重启之后整个手机上不了网 | 别重启手机：设置 → 网络急救 → 紧急恢复网络，网络立刻回来 |
| 紧急恢复之后想要过滤回来 | 同页面点「重新应用 iptables 规则」，或点「重启 AGH」 |
| 想知道到底哪里不对 | 设置 → 网络急救 → 环境自检 |
| 想重新看引导页 | 应用设置里最下方有「重新播放引导页」 |
