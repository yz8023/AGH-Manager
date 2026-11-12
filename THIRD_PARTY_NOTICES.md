# 第三方代码声明

## ZeroUI kit（`android/kit/`）

- 来源：https://github.com/Xocio/ZeroUI
- 许可：Apache License 2.0
- 用途：本 App 的 UI 组件库（Miuix / Material 3 双设计语言）
- 改动：仅删除了 `build.gradle.kts` 里的 `maven-publish` 配置与测试依赖，
  **没有修改任何 Kotlin 源码逻辑**

ZeroUI 的完整许可证见：https://github.com/Xocio/ZeroUI/blob/main/LICENSE

## 其它依赖（均通过 Gradle 从 Maven 拉取，未 vendored）

- Jetpack Compose（androidx.compose.*）—— Apache-2.0
- Miuix（top.yukonga.miuix.kmp）—— Apache-2.0 / MIT（见各模块）
- Material 3（androidx.compose.material3）—— Apache-2.0
- material-color-utilities（com.materialkolor）—— Apache-2.0
- backdrop / shapes（io.github.kyant0）—— Apache-2.0
