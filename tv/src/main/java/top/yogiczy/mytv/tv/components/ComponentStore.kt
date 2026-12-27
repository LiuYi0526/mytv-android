package top.yogiczy.mytv.tv.components

import android.util.AtomicFile
import android.system.Os
import android.system.OsConstants
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal class ComponentException(message: String) : IOException(message)
internal data class LocalComponent(val version: String, val bytes: Long, val valid: Boolean)

internal class ComponentStore(
    root: File,
    val component: NativeComponent,
    val abi: String,
) {
    private val directory = root.resolve(component.id).resolve(abi)
    private val pointer = AtomicFile(directory.resolve("current"))
    private val pack = component.packages.getValue(abi)
    private val lock = Mutex()

    private fun active(): File? {
        val name = try {
            pointer.readFully().decodeToString()
        } catch (_: IOException) {
            return null
        }
        return name.takeIf { it.matches(Regex("libs-[a-zA-Z0-9-]+")) }
            ?.let(directory::resolve)?.takeIf(File::isDirectory)
    }

    private fun matches(dir: File): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        for (name in component.libraries) {
            val file = dir.resolve(name)
            if (!file.isFile || !OsConstants.S_ISREG(Os.lstat(file.path).st_mode)) {
                Log.w("ComponentStore", "Missing or invalid file: $name")
                return false
            }
            file.inputStream().use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
        }
        val actual = digest.digest().toHexString()
        if (actual == pack.librariesSha256) return true
        Log.w("ComponentStore", "Invalid $abi digest $actual, sizes=" +
            component.libraries.map { dir.resolve(it).length() })
        return false
    }

    suspend fun inspect(): LocalComponent? = lock.withLock {
        val dir = active()
        cleanExcept(dir)
        if (dir == null) return@withLock null
        val version = dir.resolve("version").takeIf { it.isFile }?.readText().orEmpty()
        LocalComponent(version, dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            version == component.version && matches(dir))
    }

    suspend fun load(loader: (File) -> Unit) = lock.withLock {
        val dir = active() ?: throw ComponentException("组件未安装")
        if (dir.resolve("version").readText() != component.version || !matches(dir)) {
            throw ComponentException("组件校验失败，请重新下载")
        }
        loader(dir)
    }

    suspend fun install(fetch: suspend (File) -> Unit) = lock.withLock {
        directory.mkdirs()
        val archive = directory.resolve("package.part")
        val stage = directory.resolve("libs-" + java.util.UUID.randomUUID())
        var committed = false
        try {
            fetch(archive)
            if (!pack.accepts(archive)) throw ComponentException("组件下载校验失败")
            if (!stage.mkdir()) throw ComponentException("无法创建组件目录")
            // Only pinned archives reach the ZIP reader. Never use an archive path as a file name.
            val remaining = component.libraries.associateBy { "jni/$abi/$it" }.toMutableMap()
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (remaining.isNotEmpty()) {
                    val entry = zip.nextEntry ?: throw ComponentException("组件文件缺失")
                    val name = remaining.remove(entry.name) ?: throw ComponentException("组件文件不匹配")
                    val file = stage.resolve(name)
                    file.outputStream().use { out ->
                        if (!file.setReadOnly()) throw ComponentException("无法保护组件文件")
                        zip.copyTo(out, 65536)
                        out.fd.sync()
                    }
                }
            }
            if (!matches(stage)) throw ComponentException("解压后组件校验失败")
            stage.resolve("version").writeText(component.version)
            val out = pointer.startWrite()
            try {
                out.write(stage.name.encodeToByteArray())
                pointer.finishWrite(out)
            } catch (e: IOException) {
                pointer.failWrite(out)
                throw e
            }
            committed = active() == stage
            if (!committed) throw ComponentException("无法保存组件版本")
            cleanExcept(stage)
        } finally {
            archive.delete()
            if (!committed) stage.deleteRecursively()
        }
    }

    suspend fun remove() = lock.withLock {
        pointer.delete()
        if (!directory.deleteRecursively()) throw ComponentException("组件删除失败")
    }

    private fun cleanExcept(keep: File?) {
        directory.listFiles()?.filter { it != keep && (it.name.startsWith("libs-") || it.name == "package.part") }
            ?.forEach { it.deleteRecursively() }
    }
}

internal fun ComponentPackage.accepts(file: File): Boolean {
    if (file.length() != length) return false
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().toHexString() == archiveSha256
}
