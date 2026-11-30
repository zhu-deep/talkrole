# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in the Android SDK tools proguard-defaults.txt file.

# Keep Retrofit interfaces
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response

# Keep Gson serialized classes
-keepattributes Signature
-keepattributes *Annotation*
# R8 会删除「App 代码没有直接读取」的字段（如 LlmRequest.model），
# 但 Gson 是靠反射把这些字段写进请求 JSON 的；字段被删后请求缺 model，服务端返回 422。
# 因此保留所有带 @SerializedName 的模型类及其字段（类名可混淆，字段靠注解映射）。
-keepclasseswithmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep ONNX Runtime
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Keep sherpa-onnx：JNI 按类名 com.k2fsa.sherpa.onnx.* 绑定 native 方法，禁止混淆
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# Keep JNI 流式回调适配器：native 层按精确签名反射调用 invoke(float[])
-keep class com.english.oralstudy.data.tts.JniTtsCallback {
    public java.lang.Integer invoke(float[]);
}
