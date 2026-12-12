package voice.media.api

import java.nio.file.Path
import java.io.InputStream

interface ObjectStore {
    fun store(key: String, path: Path, contentType: String)
    fun remove(key: String)
    fun download(key: String, path: Path)
    fun size(key: String): Long?
    fun browserUrl(key: String): String
    fun open(key: String, offset: Long, length: Long): InputStream
}
