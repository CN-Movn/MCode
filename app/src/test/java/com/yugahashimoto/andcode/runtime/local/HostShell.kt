package com.yugahashimoto.andcode.runtime.local

import java.io.File

/** Real POSIX shell for host-side probes. Only modify the spawned process's environment. */
internal fun hostShell(script: String, interactive: Boolean = false): ProcessBuilder {
    val flags = if (interactive) listOf("-i", "-c") else listOf("-c")
    val shell =
        if (File.separatorChar == '\\') {
            System.getenv("PATH").orEmpty().split(File.pathSeparatorChar)
                .asSequence()
                .filter { it.isNotBlank() }
                .map { File(it.trim('"')) }
                .filter { it.isAbsolute }
                .flatMap { dir ->
                    sequence {
                        yield(File(dir, "sh.exe"))
                        if (File(dir, "git.exe").isFile && dir.parentFile != null) {
                            yield(File(dir.parentFile, "usr/bin/sh.exe"))
                        }
                    }
                }
                .firstOrNull(File::isFile)
        } else {
            null
        }
    // ProcessBuilder can retain both Path and PATH on Windows. Set MSYS paths after
    // entering sh so its external commands (sleep, cat) are resolved consistently.
    val command = if (shell != null) "export PATH=/usr/bin:\$PATH; $script" else script
    return ProcessBuilder(listOf(shell?.absolutePath ?: "sh") + flags + command)
}
