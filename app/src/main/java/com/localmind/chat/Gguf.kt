package com.localmind.chat

import android.os.Build
import android.os.Process

// Keep the package and observer signatures in sync with TerraOne's JNI.
// 32-bit Android can still launch the desktop and use the other tools.
internal object Gguf {
    val abi: String? = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS.firstOrNull {
        it == "arm64-v8a" || it == "x86_64"
    } else null

    fun load() {
        checkNotNull(abi)
        System.loadLibrary("localmind_gguf")
    }

    external fun open(path: ByteArray): Long
    external fun openForGpu(path: ByteArray): Long
    external fun close(handle: Long)
    external fun replyObserved(
        handle: Long, roles: Array<ByteArray>, messages: Array<ByteArray>, observer: ReplyObserver
    ): ByteArray
}

internal class ReplyObserver(private val alive: () -> Boolean, private val partial: (String) -> Unit) {
    fun active(): Boolean = alive()
    fun show(text: String) = partial(text)
    fun update(bytes: ByteArray) = partial(bytes.decodeToString().trimEnd('\uFFFD'))
}
