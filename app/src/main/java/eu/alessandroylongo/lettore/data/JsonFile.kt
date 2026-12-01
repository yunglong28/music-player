package eu.alessandroylongo.lettore.data

import androidx.core.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** File JSON scritto in modo atomico: un'interruzione non lo corrompe. */
class JsonFile<T>(file: File, private val serializer: KSerializer<T>) {

    private val atomic = AtomicFile(file)
    private val mutex = Mutex()

    suspend fun read(): T? = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString(serializer, atomic.readFully().decodeToString()) }.getOrNull()
        }
    }

    suspend fun write(value: T) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val bytes = json.encodeToString(serializer, value).encodeToByteArray()
            val stream = atomic.startWrite()
            try {
                stream.write(bytes)
                atomic.finishWrite(stream)
            } catch (e: Exception) {
                atomic.failWrite(stream)
                throw e
            }
        }
    }

    private companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
}
