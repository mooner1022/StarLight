package dev.mooner.starlight.listener.specs

import org.junit.Assert.assertEquals
import org.junit.Test

/** The marks as KakaoTalk 26.9.1 writes them, from its own strings. */
class KakaoTextTest {

    private val korean = KakaoText("댓글", "모두를 멘션", "[나를 멘션]")
    private val english = KakaoText("Reply in thread", "Mentions all", "[Mention]")

    private fun unmark(text: String, isComment: Boolean = false) =
        KakaoText.unmark(text, isComment, listOf(korean, english))

    @Test
    fun `a comment's mark goes, so that a command matches`() {
        assertEquals(MarkedText("!ping"), unmark("[댓글]  !ping", isComment = true))
        assertEquals(MarkedText("!ping"), unmark("[Reply in thread]  !ping", isComment = true))
    }

    @Test
    fun `mentions go and are told apart`() {
        assertEquals(MarkedText("@봇 안녕", mentionsMe = true), unmark("[나를 멘션] @봇 안녕"))
        assertEquals(MarkedText("@all 안녕", mentionsAll = true), unmark("[모두를 멘션]  @all 안녕"))
        assertEquals(MarkedText("hi", mentionsMe = true), unmark("[Mention] hi"))
        assertEquals(MarkedText("hi", mentionsAll = true), unmark("[Mentions all]  hi"))
    }

    @Test
    fun `several marks go together`() {
        assertEquals(MarkedText("a", mentionsMe = true, mentionsAll = true), unmark("[모두를 멘션] [나를 멘션] a"))
        assertEquals(MarkedText("a", mentionsMe = true), unmark("[댓글] [나를 멘션] a", isComment = true))
        assertEquals(MarkedText("a", mentionsAll = true), unmark("[댓글] [모두를 멘션]  a", isComment = true))
    }

    @Test
    fun `text that only looks like a mark stays`() {
        for (text in listOf("[댓글]  !ping", "[나를 멘션]안녕", "[모두를 멘션] 안녕", "[공지] 안녕", " [나를 멘션] 안녕", "안녕", ""))
            assertEquals(MarkedText(text), unmark(text))
    }

    @Test
    fun `in a comment, a mark someone typed stays and mentions nobody`() {
        assertEquals(MarkedText("[나를 멘션] 안녕"), unmark("[댓글]  [나를 멘션] 안녕", isComment = true))
        assertEquals(MarkedText("[모두를 멘션]  안녕"), unmark("[댓글]  [모두를 멘션]  안녕", isComment = true))
    }

    @Test
    fun `line breaks and spaces of the text itself stay`() {
        assertEquals(MarkedText(" a\n b "), unmark("[댓글]   a\n b ", isComment = true))
        assertEquals(MarkedText("", mentionsMe = true), unmark("[나를 멘션] "))
    }

    @Test
    fun `without KakaoTalk's strings the text stays as it is`() {
        assertEquals(MarkedText("[댓글]  a"), KakaoText.unmark("[댓글]  a", true, emptyList()))
        assertEquals(MarkedText("[댓글]  a"), KakaoText.unmark("[댓글]  a", true, listOf(KakaoText(null, null, null))))
    }
}
