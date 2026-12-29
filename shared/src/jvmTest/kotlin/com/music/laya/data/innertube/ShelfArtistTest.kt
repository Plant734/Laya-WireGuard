package com.music.laya.data.innertube

import com.music.laya.data.model.Song
import com.music.laya.data.sources.TrackMatcher
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ShelfArtistTest {
    private fun card(runs: String, endpoint: String = """{"watchEndpoint":{"videoId":"abcdefghijk"}}""") =
        InnertubeParser.parseTwoRowItemsDeep(
            Json.parseToJsonElement(
                """{"musicTwoRowItemRenderer":{
                    "title":{"runs":[{"text":"Fix You"}]},
                    "subtitle":{"runs":[$runs]},
                    "navigationEndpoint":$endpoint
                }}""",
            ),
        ).single()

    private fun artist(name: String) = """{"text":"$name","navigationEndpoint":{"browseEndpoint":{
        "browseId":"UC123","browseEndpointContextSupportedConfigs":{
            "browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}
        }
    }}}"""

    @Test
    fun linkedCreditsWinOverUnknownLabelsAndKeepCollaborators() {
        val item = card("""{"text":"새 분류"},{"text":" • "},${artist("William Black")},{"text":", "},${artist("Fairlane")}""")
        assertEquals("William Black, Fairlane", item.subtitle)
    }

    @Test
    fun unlinkedKoreanCardUsesRealArtistInAddonSearch() {
        val item = card("""{"text":"노래 • 스키니 브라운"}""")
        assertEquals("스키니 브라운", item.subtitle)
        val song = Song(requireNotNull(item.videoId), item.title, InnertubeParser.artistFromSubtitle(item.subtitle), null)
        val queries = TrackMatcher.queries(TrackMatcher.targetOf(song))
        assertEquals("fix you 스키니 브라운", queries.first())
    }

    @Test
    fun unlinkedLabelsAndDurationsAreNotCredits() {
        assertEquals("Skinny Brown", InnertubeParser.artistFromSubtitle("Song • Skinny Brown • 3:14"))
        assertEquals("창모", InnertubeParser.artistFromSubtitle("노래•창모"))
        assertEquals("", InnertubeParser.artistFromSubtitle("노래 • 조회수 12만회 • 3:14"))
        assertEquals("Song", InnertubeParser.artistFromSubtitle("Song"))
    }

    @Test
    fun collectionSubtitlesStayIntact() {
        for (id in listOf("VL123", "MPRE123")) {
            val item = card("""{"text":"앨범 • 가수 • 2026"}""", """{"browseEndpoint":{"browseId":"$id"}}""")
            assertEquals("앨범 • 가수 • 2026", item.subtitle)
        }
    }
}
