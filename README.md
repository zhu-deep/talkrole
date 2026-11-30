# Android 英语口语学习 App

## 项目信息
- **包名**: com.english.oralstudy
- **minSdk**: 27
- **targetSdk**: 35
- **compileSdk**: 35

## 技术栈
- **UI**: Jetpack Compose + Material 3
- **Compose BOM**: 2026.09.00 (固定版本)
- **网络**: Retrofit + OkHttp + Gson
- **本地存储**: Room (KSP)
- **AI 模型**: ONNX Runtime Android
- **OCR**: tesseract4android 4.9.0 (JitPack)
- **PDF**: PDFBox-Android 2.0.27.0

## 项目结构
```
app/src/main/java/com/english/oralstudy/
├── Constants.kt          # 全局常量配置
├── MainActivity.kt       # 应用入口
├── data/                 # 数据层 (待创建)
│   ├── local/           # Room 数据库
│   ├── remote/          # Retrofit API
│   └── repository/      # 数据仓库
├── domain/              # 领域层 (待创建)
│   ├── model/           # 数据模型
│   └── usecase/         # 用例
└── ui/                  # UI 层
    ├── theme/           # Material 3 主题
    │   ├── Color.kt
    │   ├── Theme.kt
    │   ├── Type.kt
    │   └── Shape.kt
    ├── screens/         # 页面
    │   └── HomeScreen.kt
    ├── components/      # 可复用组件 (待创建)
    └── navigation/      # 导航 (待创建)
```

## 构建说明
1. 使用 Android Studio 打开项目
2. 等待 Gradle 同步完成
3. 连接设备或启动模拟器
4. 运行 App

## 待确认项
- DeepSeek API endpoint 和模型名
- Whisper ONNX 模型文件名
- Piper TTS 模型文件名
- Tesseract 训练数据文件名
