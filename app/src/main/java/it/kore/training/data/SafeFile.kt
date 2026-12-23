package it.kore.training.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Scritture che non lasciano mai un file a metà: file temporaneo, fsync, poi sostituzione. */
object SafeFile {

    fun writeAtomic(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) throw IOException("Impossibile sostituire ${file.name}")
    }

    /** Mette da parte una copia di un file illeggibile, così il salvataggio successivo non lo cancella. */
    fun quarantine(file: File, now: Long = System.currentTimeMillis()): File? = try {
        val copy = File(file.parentFile, "${file.name}.illeggibile-$now")
        file.copyTo(copy, overwrite = false)
        copy
    } catch (e: Exception) {
        null
    }
}
