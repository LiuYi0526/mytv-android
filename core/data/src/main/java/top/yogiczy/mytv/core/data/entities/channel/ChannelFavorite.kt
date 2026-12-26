package top.yogiczy.mytv.core.data.entities.channel

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
@Immutable
data class ChannelFavorite(
    val channel: Channel,
    val iptvSourceName: String,
    val groupName: String,
    val playlistPosition: Int? = null,
) {
    companion object {
        fun ChannelFavorite.isSame(other: ChannelFavorite): Boolean {
            return iptvSourceName == other.iptvSourceName && groupName == other.groupName && channel.name == other.channel.name
        }
    }
}
