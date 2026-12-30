package dev.terra.code

import com.google.ai.edge.litertlm.Backend
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LiteRuntimeTest {
    @Test fun sdkUsesDifferentBackendsAndCompilationDirectories() {
        val root = Files.createTempDirectory("engine-test").toFile()
        try {
            val file = root.resolve("active.litertlm").apply { writeText("first") }
            val gpu = liteEngineConfig(file, true, root)
            val cpu = liteEngineConfig(file, false, root)
            assertTrue(gpu.backend is Backend.GPU)
            assertTrue(cpu.backend is Backend.CPU)
            assertEquals(file.absolutePath, gpu.modelPath)
            assertEquals(4000, gpu.maxNumTokens)
            assertNotEquals(cpu.cacheDir, gpu.cacheDir)
            file.writeText("a new file")
            assertNotEquals(gpu.cacheDir, liteEngineConfig(file, true, root).cacheDir)
        } finally { root.deleteRecursively() }
    }

    @Test fun onlyReportGpuWhenItActuallyStartsAnswering() = runBlocking {
        val runtime = LiteRuntime()
        val seen = mutableListOf<String>()
        val answer = runtime.generate(1, true, { seen.add(it) }) { gpu, emit ->
            assertTrue(gpu)
            assertEquals(LitePhase.STARTING_GPU, runtime.state.value.forModel(1))
            emit("Hi")
            assertEquals(LitePhase.GPU, runtime.state.value.forModel(1))
            "Hi!"
        }
        assertEquals(listOf("Hi"), seen)
        assertEquals("Hi!", answer)
        assertEquals(LitePhase.IDLE, runtime.state.value.forModel(2))
    }

    @Test fun gpuWorkerDeathBeforeOutputRetriesOnceAndAvoidsRepeatedFailures() = runBlocking {
        val runtime = LiteRuntime()
        val runs = mutableListOf<Boolean>()
        suspend fun send(revision: Long) = runtime.generate(revision, true, {}) { gpu, emit ->
            runs += gpu
            if (gpu) throw InferenceFailure("driver")
            assertEquals(LitePhase.RETRY_CPU, runtime.state.value.phase)
            emit("yes")
            "yes"
        }
        assertEquals("yes", send(0))
        assertEquals(LitePhase.FALLBACK, runtime.state.value.phase)
        send(0)
        send(1)
        runtime.reset()
        send(1)
        assertEquals(listOf(true, false, false, true, false, true, false), runs)
    }

    @Test fun disabledAccelerationNeverTestsGpu() = runBlocking {
        val runtime = LiteRuntime()
        runtime.generate(0, false, {}) { gpu, _ -> assertFalse(gpu); "ok" }
        assertEquals(LitePhase.CPU, runtime.state.value.phase)
    }

    @Test fun noRetryOnStopValidationOrPartialAnswer() = runBlocking {
        for (error in listOf(CancellationException(), IllegalArgumentException(), InferenceFailure("partial"))) {
            val runtime = LiteRuntime()
            var runs = 0
            val caught = runCatching {
                runtime.generate(0, true, {}) { _, emit ->
                    runs++
                    if (error is InferenceFailure) emit("A")
                    throw error
                }
            }.exceptionOrNull()
            assertSame(error, caught)
            assertEquals(1, runs)
            assertEquals(if (error is CancellationException) LitePhase.IDLE else LitePhase.FAILED, runtime.state.value.phase)
        }
    }

    @Test fun failedCpuIsNeverReportedAsWorkingFallback() = runBlocking {
        val runtime = LiteRuntime()
        val runs = mutableListOf<Boolean>()
        val result = runCatching {
            runtime.generate(2, true, {}) { gpu, _ -> runs += gpu; throw InferenceFailure("bad model") }
        }
        assertTrue(result.isFailure)
        assertEquals(listOf(true, false), runs)
        assertEquals(LitePhase.FAILED, runtime.state.value.phase)
    }
}
