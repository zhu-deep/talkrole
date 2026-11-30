package com.english.oralstudy.data.tts;

import kotlin.jvm.functions.Function1;

/**
 * sherpa-onnx JNI 流式合成回调适配器。
 *
 * native 层 CallCallback（sherpa-onnx/jni/offline-tts.cc）用 GetMethodID 按精确签名
 * "invoke([F)Ljava/lang/Integer;" 反射查找回调方法；Kotlin lambda 编译产物是
 * invoke([F)I（原始 int 返回），签名不匹配会导致 JNI abort（SIGABRT 闪退）。
 * Java 允许同名重载，故在此提供 invoke(float[]) 返回 Integer 供 JNI 反射调用；
 * Function1 接口要求的 invoke(Object) 桥接方法由 javac 自动生成，无需手写。
 * 从 Kotlin 侧看本类即 (FloatArray) -> Int，可直接传给 generateWithCallback。
 */
public final class JniTtsCallback implements Function1<float[], Integer> {

    public interface Handler {
        /** 返回 1 继续合成后续句子，返回 0 中止 */
        int onSamples(float[] samples);
    }

    private final Handler handler;

    public JniTtsCallback(Handler handler) {
        this.handler = handler;
    }

    public Integer  invoke(float[] samples) {
        return handler.onSamples(samples);
    }
}
