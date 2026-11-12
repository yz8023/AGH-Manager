# Project-specific R8 rules.
# 数据层用手写 org.json 解析，不依赖反射，这里只做保守保留，防止字段被裁掉。
-keep class org.json.** { *; }
-keepclassmembers class io.github.yz8023.aghmanager.data.** { <fields>; }
