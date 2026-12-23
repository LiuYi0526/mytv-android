package top.yogiczy.mytv.core.data.repositories.epg

import android.util.AtomicFile
import java.io.File
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.utils.Logger

/** Only the merged guide and its HTTP validators must survive Android cache eviction. */
internal object EpgGuideStorage {
    private val log = Logger.create("EpgGuideStorage")
    private var scanned = false

    @Synchronized
    fun resolve(source: EpgSource): File {
        val name = File(source.cacheFileName(EpgRepository.PARSED_CACHE_EXTENSION)).name
        if (!scanned) {
            // Include inactive guides too. Rename within app storage preserves the stamp
            // checked by the startup snapshot, projection and HTTP validators.
            val suffix = ".${EpgRepository.PARSED_CACHE_EXTENSION}"
            EpgSource.cacheDir.list().orEmpty().asSequence()
                .map { it.removeSuffix(".bak").removeSuffix(".validation") }
                .filter { it != name && it.startsWith("epg_source_") && it.endsWith(suffix) }
                .distinct().forEach { migrate(it) }
            scanned = true
        }
        return migrate(name)
    }

    private fun migrate(name: String): File {
        val dest = File(EpgSource.guideDir, name)
        val old = File(EpgSource.cacheDir, name)
        val backup = File(old.path + ".bak")
        if (!dest.exists() && !File(dest.path + ".bak").exists()) {
            // On older Android versions the backup is the last committed version.
            val committed = if (backup.isFile) backup else old
            if (!committed.isFile) return dest
            dest.parentFile?.mkdirs()
            if (!committed.renameTo(dest)) {
                log.w("主缓存迁移失败，继续使用旧目录：$name")
                return old
            }
            if (committed == backup) old.delete()
            log.i("已迁移节目单主缓存：$name，${dest.length()} 字节")
        }
        val validation = File(dest.path + ".validation")
        val oldValidation = File(old.path + ".validation")
        val validationBackup = File(oldValidation.path + ".bak")
        val committed = if (validationBackup.isFile) validationBackup else oldValidation
        if (committed.isFile && !validation.exists() && !File(validation.path + ".bak").exists()) {
            if (committed.renameTo(validation)) {
                if (committed == validationBackup) oldValidation.delete()
            } else {
                log.w("校验信息迁移失败，下次重新检查节目单：$name")
            }
        }
        return dest
    }

    @Synchronized
    fun clearLegacy(source: EpgSource) {
        val name = File(source.cacheFileName(EpgRepository.PARSED_CACHE_EXTENSION)).name
        for (dir in listOf(EpgSource.cacheDir, EpgSource.guideDir)) {
            val file = File(dir, name)
            AtomicFile(file).delete()
            AtomicFile(File(file.path + ".validation")).delete()
        }
    }
}
