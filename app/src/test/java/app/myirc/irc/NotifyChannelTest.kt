package app.myirc.irc

import app.myirc.messageChannelId
import org.junit.Assert.*
import org.junit.Test

class NotifyChannelTest {
    @Test fun fourDistinctStableIds() {
        val ids = listOf(true to true, true to false, false to true, false to false).map { (s, v) -> messageChannelId(s, v) }
        assertEquals(4, ids.toSet().size)
        assertEquals(messageChannelId(true, false), messageChannelId(true, false))
    }
}
