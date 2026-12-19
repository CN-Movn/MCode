package com.yugahashimoto.andcode.runtime.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun readExistingPayload(
    file: File,
    json: Json,
    fileName: String,
): JsonObject {
    if (!file.isFile) return JsonObject(emptyMap())
    return runCatching {
        json.parseToJsonElement(file.readText()).jsonObject
    }.getOrElse { error ->
        throw IllegalStateException(
            "Existing OpenCode $fileName is invalid and was not modified",
            error,
        )
    }
}

internal fun writeFileAtomically(
    destination: File,
    content: String,
) {
    destination.parentFile?.mkdirs()
    val temporary = File(destination.parentFile, "${destination.name}.tmp")
    temporary.delete()
    try {
        FileOutputStream(temporary).use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        temporary.setReadable(true, true)
        temporary.setWritable(true, true)
        Files.move(
            temporary.toPath(),
            destination.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
        destination.setReadable(true, true)
        destination.setWritable(true, true)
    } finally {
        temporary.delete()
    }
}
