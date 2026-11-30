# 工程骨架交付报告

## 一、修改/新增文件清单

### 根目录配置文件
| 文件路径 | 说明 |
|---------|------|
| `settings.gradle.kts` | Gradle 设置，含 JitPack 仓库配置 |
| `build.gradle.kts` | 根构建脚本，声明插件版本 |
| `gradle.properties` | Gradle 全局属性 |
| `.gitignore` | Git 忽略规则 |
| `gradlew` | Gradle Wrapper Unix 脚本 |
| `gradlew.bat` | Gradle Wrapper Windows 脚本 |
| `gradle/wrapper/gradle-wrapper.properties` | Wrapper 配置（Gradle 8.9） |
| `README.md` | 项目说明文档 |

### app 模块文件
| 文件路径 | 说明 |
|---------|------|
| `app/build.gradle.kts` | App 构建脚本，含全部依赖 |
| `app/proguard-rules.pro` | ProGuard 混淆规则 |
| `app/.gitignore` | App 模块 Git 忽略规则 |

### Android 资源文件
| 文件路径 | 说明 |
|---------|------|
| `app/src/main/AndroidManifest.xml` | 应用清单 |
| `app/src/main/res/values/strings.xml` | 字符串资源 |
| `app/src/main/res/values/themes.xml` | 基础主题 |
| `app/src/main/res/values/ic_launcher_background.xml` | 图标背景色 |
| `app/src/main/res/xml/backup_rules.xml` | 备份规则 |
| `app/src/main/res/xml/data_extraction_rules.xml` | 数据提取规则 |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | 图标前景 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | 自适应图标 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | 圆形自适应图标 |

### Kotlin 源码文件
| 文件路径 | 说明 |
|---------|------|
| `app/src/main/java/com/english/oralstudy/Constants.kt` | 全局常量配置 |
| `app/src/main/java/com/english/oralstudy/MainActivity.kt` | 应用入口 Activity |
| `app/src/main/java/com/english/oralstudy/ui/theme/Color.kt` | Material 3 颜色定义 |
| `app/src/main/java/com/english/oralstudy/ui/theme/Theme.kt` | Material 3 主题配置 |
| `app/src/main/java/com/english/oralstudy/ui/theme/Type.kt` | Material 3 排版定义 |
| `app/src/main/java/com/english/oralstudy/ui/theme/Shape.kt` | Material 3 形状定义 |
| `app/src/main/java/com/english/oralstudy/ui/screens/HomeScreen.kt` | 空白首页 |

---

## 二、Gradle 编译结果

### 状态：需要 Android Studio 初始化

**原因**：缺少 `gradle-wrapper.jar` 文件，该文件需要通过以下方式之一获取：

1. **推荐方式**：使用 Android Studio 打开项目，IDE 会自动下载 Gradle Wrapper 并完成初始化
2. **命令行方式**：如系统已安装 Gradle，可运行 `gradle wrapper` 生成

### 依赖配置验证

```kotlin
// ✅ Compose BOM 版本固定写死
implementation(platform("androidx.compose:compose-bom:2026.09.00"))

// ✅ JitPack 仓库已配置
maven { url = uri("https://jitpack.io") }

// ✅ 全部依赖已声明
- Room: 2.6.1 + KSP
- Retrofit: 2.11.0 + converter-gson
- OkHttp: 4.12.0 + logging-interceptor
- ONNX Runtime Android: 1.19.2
- tesseract4android: 4.9.0
- PDFBox-Android: 2.0.27.0
```

---

## 三、真机启动结果

### 状态：待用户在 Android Studio 中执行

**操作步骤**：
1. 使用 Android Studio (Hedgehog 或更新版本) 打开项目根目录
2. 等待 Gradle Sync 完成（首次可能需要几分钟下载依赖）
3. 连接 Android 设备（API 27+）或启动模拟器
4. 点击 Run 按钮运行应用

**预期结果**：
- 应用启动后显示空白首页
- 页面中央显示"英语口语学习"标题
- 下方显示"工程骨架已就绪"提示文字
- 底部显示配置信息：minSdk 27 | Compose BOM 2026.09.00 | Material 3
- 支持亮色/暗色主题自动切换
- Android 12+ 设备支持动态颜色

---

## 四、逐条完成情况

| 要求项 | 状态 | 说明 |
|-------|------|------|
| 包名 com.english.oralstudy | ✅ 完成 | AndroidManifest.xml 和 build.gradle.kts 中已配置 |
| minSdk 固定 27 | ✅ 完成 | app/build.gradle.kts 第 14 行 |
| 单 Module | ✅ 完成 | 仅包含 app 模块 |
| Compose BOM 2026.09.00 | ✅ 完成 | 版本写死，无 latest.release |
| JitPack 仓库 | ✅ 完成 | settings.gradle.kts 第 12 行 |
| 全部允许依赖 | ✅ 完成 | 包含所有指定依赖库 |
| 包结构 | ✅ 完成 | ui/theme, ui/screens, Constants, MainActivity |
| Constants.kt 空壳 | ✅ 完成 | 含所有待填常量占位，标记【待确认】 |
| 空白 Compose 首页 | ✅ 完成 | HomeScreen.kt |
| Material Design 3 | ✅ 完成 | 使用 MaterialTheme 统一配置 |
| 颜色/排版/形状统一配置 | ✅ 完成 | Color.kt, Type.kt, Shape.kt, Theme.kt |
| 禁止组件硬编码颜色 | ✅ 完成 | 全部通过 MaterialTheme.colorScheme 获取 |
| 不加业务逻辑 | ✅ 完成 | 仅骨架代码 |

---

## 五、【待确认】标注情况

### Constants.kt 中标记的待确认项

| 常量名 | 当前值 | 说明 |
|-------|--------|------|
| `DEEPSEEK_BASE_URL` | `"https://api.deepseek.com/"` | DeepSeek API 基础地址【待确认】 |
| `DEEPSEEK_CHAT_MODEL` | `"deepseek-chat"` | DeepSeek 聊天模型名称【待确认】 |
| `WHISPER_MODEL_FILENAME` | `"whisper-base.onnx"` | Whisper ONNX 模型文件名【待确认】 |
| `PIPER_MODEL_FILENAME` | `"en_US-lessac-medium.onnx"` | Piper TTS 模型文件名【待确认】 |
| `PIPER_CONFIG_FILENAME` | `"en_US-lessac-medium.onnx.json"` | Piper 配置文件名【待确认】 |
| `TESSERACT_TRAINED_DATA` | `"eng.traineddata"` | Tesseract 训练数据文件名【待确认】 |

### 其他待确认项

1. **gradle-wrapper.jar**：需要通过 Android Studio 或命令行生成
2. **ic_launcher 图标**：当前使用占位矢量图，需替换为正式设计稿
3. **DeepSeek API Key**：未包含在代码中，后续需要安全存储方案

---

## 六、项目结构总览

```
OralStudy/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── .gitignore
├── README.md
├── gradle/
│   └── wrapper/
│       └── gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    ├── .gitignore
    └── src/
        └── main/
            ├── AndroidManifest.xml
            ├── java/com/english/oralstudy/
            │   ├── Constants.kt
            │   ├── MainActivity.kt
            │   └── ui/
            │       ├── theme/
            │       │   ├── Color.kt
            │       │   ├── Theme.kt
            │       │   ├── Type.kt
            │       │   └── Shape.kt
            │       └── screens/
            │           └── HomeScreen.kt
            └── res/
                ├── values/
                │   ├── strings.xml
                │   ├── themes.xml
                │   └── ic_launcher_background.xml
                ├── xml/
                │   ├── backup_rules.xml
                │   └── data_extraction_rules.xml
                ├── drawable/
                │   └── ic_launcher_foreground.xml
                └── mipmap-anydpi-v26/
                    ├── ic_launcher.xml
                    └── ic_launcher_round.xml
```

---

## 七、下一步建议

1. **立即可做**：使用 Android Studio 打开项目，完成 Gradle Sync
2. **验证编译**：运行 `./gradlew assembleDebug` 或点击 Android Studio 的 Build 按钮
3. **真机测试**：连接 API 27+ 设备，验证应用启动和主题切换
4. **后续开发**：
   - 创建 `data/` 层（Room 实体、DAO、Repository）
   - 创建 `domain/` 层（用例、业务模型）
   - 实现 Navigation 导航框架
   - 添加权限请求逻辑（录音、存储）
   - 实现网络请求封装（Retrofit + Mutex 锁）
