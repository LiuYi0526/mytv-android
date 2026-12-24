package top.yogiczy.mytv.core.data.entities.iptvsource

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * 直播源列表
 */
@Serializable
@Immutable
data class IptvSourceList(
    val value: List<IptvSource> = emptyList(),
    // Only active sources participate in normal List iteration and batch refreshes.
    val archived: List<IptvSource> = emptyList(),
) : List<IptvSource> by value {
    val all: List<IptvSource> get() = value + archived

    fun save(old: IptvSource?, updated: IptvSource): IptvSourceList =
        copy(value = if (old == null) value + updated else value.map { if (it == old) updated else it })

    fun archive(source: IptvSource): IptvSourceList =
        if (source !in value) this else copy(value = value - source, archived = archived + source)

    fun restore(source: IptvSource): IptvSourceList =
        if (source !in archived) this else copy(value = value + source, archived = archived - source)

    fun remove(source: IptvSource) = copy(value = value - source, archived = archived - source)

    fun move(source: IptvSource, offset: Int): IptvSourceList {
        val from = value.indexOf(source)
        val to = from + offset
        if (from < 0 || to !in value.indices) return this
        return copy(value = value.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun mapAll(transform: (IptvSource) -> IptvSource) =
        copy(value = value.map(transform), archived = archived.map(transform))

    companion object {
        val EXAMPLE = IptvSourceList(
            listOf(
                IptvSource(
                    name = "测试直播源1",
                    url = "http://1.2.3.4/tv.txt",
                ),
                IptvSource(
                    name = "测试直播源2",
                    url = "/path/Download/tv.txt",
                    isLocal = true,
                )
            )
        )
    }
}