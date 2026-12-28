package top.yogiczy.mytv.core.data.entities.channel

/** UTC bounds of the currently loaded sliding manifest. Only its duration may be cached. */
data class NativeDvrWindow(val startAt: Long, val endAt: Long) {
    val seconds get() = (endAt - startAt) / 1000L
    fun contains(position: Long) = position in startAt until endAt
}
