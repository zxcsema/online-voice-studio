package voice.media.api

interface LiveStorage {
    fun publishSegment(source: String, destination: String)
    fun publishPlaylist(key: String, playlist: String)
    fun liveUrl(key: String): String
}
