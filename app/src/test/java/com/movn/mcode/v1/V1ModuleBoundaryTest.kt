package com.movn.mcode.v1

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class V1ModuleBoundaryTest {
    @Test
    fun `v1 module boundaries pass verification script`() {
        val repoRoot = findRepoRoot()
        val script = File(repoRoot, "scripts/verify_v1_module_boundaries.py")
        assertTrue(
            "Verification script not found at ${script.absolutePath}",
            script.isFile,
        )

        val python = findPython(repoRoot)
        assumeTrue(
            "No Python interpreter found (tried MCODE_PYTHON/PYTHON, python3, python, py -3)",
            python != null,
        )
        val interpreter = requireNotNull(python)

        val result = runCommand(interpreter + script.absolutePath, repoRoot, 120)
        assertEquals(
            "verify_v1_module_boundaries.py failed (exit=${result.exitCode}):\n${result.output}",
            0,
            result.exitCode,
        )
        assertTrue(
            "Expected PASS in verification output, got:\n${result.output}",
            result.output.contains("PASS"),
        )
    }

    private data class CommandResult(val exitCode: Int, val output: String)

    private fun findRepoRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var current: File? = start
        while (current != null) {
            if (File(current, "settings.gradle.kts").isFile) {
                return current
            }
            current = current.parentFile
        }
        error("Could not locate repository root containing settings.gradle.kts from $start")
    }

    private fun findPython(repoRoot: File): List<String>? {
        val candidates = mutableListOf<List<String>>()
        for (envName in listOf("MCODE_PYTHON", "PYTHON")) {
            val raw = System.getenv(envName)?.trim().orEmpty()
            if (raw.isNotEmpty()) {
                val unquoted = raw.removeSurrounding("\"")
                val parts =
                    if (File(unquoted).isFile) {
                        listOf(unquoted)
                    } else {
                        raw.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    }
                if (parts.isNotEmpty()) {
                    candidates += parts
                }
            }
        }
        candidates += listOf("python3")
        candidates += listOf("python")
        candidates += listOf("py", "-3")

        val seen = mutableSetOf<List<String>>()
        return candidates.firstOrNull { candidate ->
            if (!seen.add(candidate)) {
                return@firstOrNull false
            }
            try {
                runCommand(candidate + "--version", repoRoot, 15).exitCode == 0
            } catch (_: IOException) {
                false
            }
        }
    }

    private fun runCommand(
        command: List<String>,
        workDir: File,
        timeoutSeconds: Long,
    ): CommandResult {
        val process =
            ProcessBuilder(command)
                .directory(workDir)
                .redirectErrorStream(true)
                .start()
        val output = StringBuilder()
        val reader =
            Thread {
                process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { stream ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        output.append(buffer, 0, count)
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }

        val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
            reader.join(5000)
            throw AssertionError(
                "Command timed out after ${timeoutSeconds}s: ${command.joinToString(" ")}\n$output",
            )
        }
        reader.join(5000)
        return CommandResult(process.exitValue(), output.toString())
    }
}
