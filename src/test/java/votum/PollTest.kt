package votum

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PollTest {
    private val poll = Poll("Когда?", listOf("Сегодня", "Завтра"))

    @Test fun savesVotes() {
        poll.vote(1, "a")
        poll.vote(0, "b")
        val result = Poll(JSONObject(poll.save())).result("123456", "a")
        assertEquals(1, result.getInt("choice"))
        assertEquals("[1,1]", result.getJSONArray("counts").toString())
        assertFalse(result.has("voters"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun repeatVote() {
        poll.vote(0, "a")
        poll.vote(1, "a")
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateOptions() { Poll("Куда?", listOf("Парк", "парк")) }

    @Test(expected = IllegalArgumentException::class)
    fun wrongIndex() { poll.vote(2, "b") }
}
