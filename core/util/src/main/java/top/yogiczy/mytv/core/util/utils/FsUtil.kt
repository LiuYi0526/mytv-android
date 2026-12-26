package top.yogiczy.mytv.core.util.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

object FsUtil {
    /**
     * 递归计算文件夹大小（后台汇总后单次发射总字节数，避免逐文件发射触发主线程高频重组）
     */
    fun getDirSizeFlow(dir: File): Flow<Long> = flow {
        val totalSize = if (dir.exists() && dir.isDirectory) {
            calculateDirSize(dir)
        } else {
            0L
        }
        emit(totalSize)
    }.flowOn(Dispatchers.IO)

    private fun calculateDirSize(file: File): Long {
        var totalSize = 0L
        file.listFiles()?.forEach { child ->
            if (child.isFile) {
                totalSize += child.length()
            } else if (child.isDirectory) {
                totalSize += calculateDirSize(child)
            }
        }
        return totalSize
    }
}