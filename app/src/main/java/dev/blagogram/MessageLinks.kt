package dev.blagogram

import java.time.Instant

private const val uuidPattern = "[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"
internal val linkPattern = Regex("blagogram://message/($uuidPattern)/($uuidPattern)/([0-9]{10,12})-([0-9]{1,9})")

internal fun messageLink(chat: String, id: String, created: String): String {
    val time = Instant.parse(created)
    return "blagogram://message/$chat/$id/${time.epochSecond}-${time.nano}"
}

internal data class MessageLocation(val chat: String,val id: String,val before: String)

internal fun parseMessage(s: String): MessageLocation? {
    val match = linkPattern.matchEntire(s) ?: return null
    val (chat,id,seconds,nanos) = match.destructured
    // The room endpoint excludes its timestamp cursor. PostgreSQL uses microsecond precision.
    return MessageLocation(chat,id,Instant.ofEpochSecond(seconds.toLong(),nanos.toLong()).plusNanos(1000).toString())
}
