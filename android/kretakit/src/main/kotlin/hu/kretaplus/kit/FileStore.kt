package hu.kretaplus.kit

import kotlinx.serialization.KSerializer
import java.io.File

/** JSON file store for snapshots, status and settings. Writes are atomic (temp file + rename). */
class FileStore(val directory: File) {
    init { directory.mkdirs() }

    fun file(name: String) = File(directory, name)

    fun <T> save(serializer: KSerializer<T>, value: T, name: String) {
        runCatching {
            val tmp = File(directory, "$name.tmp")
            tmp.writeText(KretaJson.encodeToString(serializer, value))
            if (!tmp.renameTo(file(name))) { file(name).delete(); tmp.renameTo(file(name)) }
        }
    }

    fun <T> load(serializer: KSerializer<T>, name: String): T? =
        runCatching { KretaJson.decodeFromString(serializer, file(name).readText()) }.getOrNull()

    fun remove(name: String) { file(name).delete() }
}
