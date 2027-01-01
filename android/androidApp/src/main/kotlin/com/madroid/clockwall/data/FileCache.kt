package com.madroid.clockwall.data

import com.madroid.clockwall.repo.CachedFile
import com.madroid.clockwall.repo.DataCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads kept as plain files in the app's private storage, exactly as received.
 * Each write goes to a temporary file first and is then renamed, so a cut-off write never
 * replaces the last good copy. The file's modified time records when it was downloaded.
 */
class FileCache(private val dir: File) : DataCache {
    init { dir.mkdirs() }

    override suspend fun read(name: String): CachedFile? = withContext(Dispatchers.IO) {
        val f = File(dir, name)
        if (!f.isFile) null else runCatching { CachedFile(f.readText(Charsets.UTF_8), f.lastModified()) }.getOrNull()
    }

    override suspend fun write(name: String, text: String, savedAt: Long) = withContext(Dispatchers.IO) {
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        tmp.setLastModified(savedAt)
        val dest = File(dir, name)
        if (!tmp.renameTo(dest)) {
            dest.delete()
            tmp.renameTo(dest)
        }
        dest.setLastModified(savedAt)
        Unit
    }

    override suspend fun delete(name: String) = withContext(Dispatchers.IO) { File(dir, name).delete(); Unit }
}
