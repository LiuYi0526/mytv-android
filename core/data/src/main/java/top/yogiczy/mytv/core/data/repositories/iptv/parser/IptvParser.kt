package top.yogiczy.mytv.core.data.repositories.iptv.parser

import kotlinx.serialization.Serializable
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.utils.ChannelAlias

/**
 * 直播源数据解析接口
 */
interface IptvParser {
    /**
     * 是否支持该直播源格式
     */
    fun isSupport(url: String, data: String): Boolean

    /**
     * 解析直播源数据
     */
    suspend fun parse(data: String): List<ChannelItem>

    suspend fun getEpgUrl(data: String): String? {
        return null
    }

    suspend fun getEpgUrls(data: String): List<String> = listOfNotNull(getEpgUrl(data))

    companion object {
        val instances = listOf(
            M3uIptvParser(),
            TxtIptvParser(),
            DefaultIptvParser(),
        )
    }

    @Serializable
    data class ChannelItem(
        val groupName: String,
        val name: String,
        val epgName: String = name,
        val url: String,
        val logo: String? = null,
        val httpUserAgent: String? = null,
        val manifestType: String? = null,
        val licenseType: String? = null,
        val licenseKey: String? = null,
        val sampleAesKey: String? = null,
        val sampleAesIv: String? = null,
        val epgId: String = "",
        val catchup: String? = null,
        val catchupSource: String? = null,
        val pltv2tvod: Boolean = true,
        val httpReferrer: String? = null,
        val httpOrigin: String? = null,
        val timeshiftSource: String? = null,
        val catchupWindowSeconds: Long? = null,
    ) {
        companion object {
            private fun List<ChannelItem>.toChannelList(): ChannelList {
                return ChannelList(groupBy { it.name }
                    .map { (channelName, channelList) ->
                        val first = channelList.first()

                        Channel(
                            name = channelName,
                            standardName = ChannelAlias.standardChannelName(channelName),
                            epgName = ChannelAlias.standardChannelName(first.epgName),
                            epgId = first.epgId,
                            lineList = ChannelLineList(
                                channelList.distinctBy { it.url }
                                    .map {
                                        ChannelLine(
                                            url = it.url,
                                            httpUserAgent = it.httpUserAgent,
                                            httpReferrer = it.httpReferrer,
                                            httpOrigin = it.httpOrigin,
                                            manifestType = it.manifestType,
                                            licenseType = it.licenseType,
                                            licenseKey = it.licenseKey,
                                            sampleAesKey = it.sampleAesKey,
                                            sampleAesIv = it.sampleAesIv,
                                            catchup = it.catchup,
                                            catchupSource = it.catchupSource,
                                            timeshiftSource = it.timeshiftSource,
                                            catchupWindowSeconds = it.catchupWindowSeconds,
                                            pltv2tvod = it.pltv2tvod,
                                        )
                                    }
                            ),
                            logo = first.logo,
                        )
                    })
            }

            fun List<ChannelItem>.toChannelGroupList(): ChannelGroupList {
                return ChannelGroupList(groupBy { it.groupName }
                    .map { (groupName, channelList) ->
                        ChannelGroup(
                            name = groupName,
                            channelList = channelList.toChannelList(),
                        )
                    })
            }
        }
    }
}
