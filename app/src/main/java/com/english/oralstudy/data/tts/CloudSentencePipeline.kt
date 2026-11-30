package com.english.oralstudy.data.tts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 逐句朗读的「预取 + 播放」流水线（云端 CosyVoice / MiniMax，离线 Kokoro 共用）
 *
 * 为什么要预取：老写法是播完一句才去请求下一句，句与句之间要干等一次网络往返
 * （真机实测 0.6~1.3 秒死空气），听起来就是"一句一顿"，反而不如整段合成连贯。
 * 这里让通道容量为 1：播这一句的同时把下一句的音频准备好，句间只剩播放器启动的
 * 几十毫秒，停顿长度交回给音频文件自带的尾部静音（约 0.3 秒，接近真人换气）
 *
 * 计费不受影响：合成的还是那几句、同样的字符数，只是提前了一点。
 * 唯一的额外开销是用户中途打断时，正在预取的那一句已经扣掉的钱（约 50 字符）。
 *
 * 泛型化后离线也能用：T=句子，R=合成好的 PCM（FloatArray）或音频文件。
 */
internal object CloudSentencePipeline {

    /**
     * @param prepare 把一句文本变成可播放的音频文件（命中缓存则直接返回，不请求服务端）
     * @param play    播放这个文件并挂起到播完
     * @param isStopped 用户是否已打断——打断后立即停止后续请求，不再扣钱
     */
    suspend fun <T, R> playPrefetched(
        sentences: List<T>,
        isStopped: () -> Boolean,
        prepare: suspend (T) -> R,
        play: suspend (R) -> Unit
    ) = coroutineScope {
        val ready = Channel<Result<R>>(capacity = 1)

        val prefetcher = launch(Dispatchers.IO) {
            try {
                for (sentence in sentences) {
                    if (isStopped()) break
                    val result = runCatching { prepare(sentence) }
                    val failed = result.isFailure
                    ready.send(result)
                    if (failed) break
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e  // 被打断/协程被取消必须原样上抛，不能当成发送失败吞掉
            } catch (e: Exception) {
                // 只剩"通道已关"这一种可能：消费者已提前退出，本协程随后在 finally 里收尾
            } finally {
                ready.close()
            }
        }

        try {
            for (result in ready) {
                play(result.getOrThrow())
                if (isStopped()) break
            }
        } finally {
            // 播完/出错/被打断都走到这里：预取协程若卡在 send 或网络请求上，必须显式取消，
            // 否则 coroutineScope 会一直等它，表现为"打断后这一次朗读永不结束"
            prefetcher.cancel()
        }
    }
}
