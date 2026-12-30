package com.ritune.core.testing.evals

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/** One JSON line per trace, appended as each finishes, so a run can stop at any point. */
class TraceStore(
    private val file: File,
    private val secrets: List<String> = emptyList(),
) {
    // Defaults are written too, or the schema version would be missing from every line.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** The latest trace for each id. */
    fun read(): Map<String, CaseTrace> = history().associateBy { it.id }

    /** Every trace in the order written. A line cut off by a killed run is skipped. */
    fun history(): List<CaseTrace> {
        if (!file.exists()) return emptyList()
        return file.readLines()
            .mapNotNull { runCatching { json.decodeFromString<CaseTrace>(it) }.getOrNull() }
    }

    /** Keeps one copy of [text] and returns the hash that traces use to point at it. */
    fun snapshot(text: String): String {
        val hash = hashOf(text)
        val copy = File(file.absoluteFile.parentFile, "snapshots/$hash.txt")
        if (!copy.exists()) {
            copy.parentFile?.mkdirs()
            copy.writeText(text)
        }
        return hash
    }

    fun append(trace: CaseTrace) {
        file.parentFile?.mkdirs()
        val line = secrets.filter { it.isNotBlank() }
            .fold(json.encodeToString(trace)) { text, secret ->
                text.replace(secret, "[redacted]") }
        val broken = file.exists() && file.length() > 0
                && !file.readText().endsWith('\n')
        file.appendText((if (broken) "\n" else "") + line + "\n")
    }
}

internal fun hashOf(text: String): String = MessageDigest.getInstance("SHA-256")
    .digest(text.toByteArray())
    .take(6)
    .joinToString("") { "%02x".format(it) }
