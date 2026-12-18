package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import com.example.data.ai.GeminiChatService
import com.example.data.local.ChatAttachment
import com.example.data.local.ChatSessionEntity
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.MarkdownParser
import com.example.ui.markdown.parseInlineMarkdown
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.HistoryGroup
import com.example.voice.VoiceController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AskMeLogicTest {

    @Test
    fun markdownParser_parsesHeadingsCodeBlocksTablesAndLists() {
        val sample = """
            # Solution
            Here is the **Python** code:

            ```python
            def add(a, b):
                return a + b
            ```

            | Input | Output |
            | --- | --- |
            | 2 + 3 | 5 |

            - First bullet
            1. First step
            > Verified result
        """.trimIndent()

        val blocks = MarkdownParser.parse(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals("Solution", (blocks[0] as MarkdownBlock.Heading).text)

        assertTrue(blocks[1] is MarkdownBlock.Paragraph)

        val codeBlock = blocks[2] as MarkdownBlock.CodeBlock
        assertEquals("python", codeBlock.language)
        assertTrue(codeBlock.code.contains("return a + b"))

        val table = blocks[3] as MarkdownBlock.Table
        assertEquals(listOf("Input", "Output"), table.headers)
        assertEquals(listOf("2 + 3", "5"), table.rows.first())

        assertTrue(blocks[4] is MarkdownBlock.BulletItem)
        assertTrue(blocks[5] is MarkdownBlock.OrderedItem)
        assertTrue(blocks[6] is MarkdownBlock.BlockQuote)
    }

    @Test
    fun markdownParser_supportsUnclosedCodeBlockWhileStreaming() {
        val streaming = """
            Let's write Kotlin:
            ```kotlin
            fun greet() = println("Hi")
        """.trimIndent()

        val blocks = MarkdownParser.parse(streaming)
        assertEquals(2, blocks.size)
        val codeBlock = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertTrue(codeBlock.code.contains("fun greet()"))
    }

    @Test
    fun groupSessionsChronologically_bucketsCorrectly() {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayNoon = cal.timeInMillis
        val yesterdayNoon = todayNoon - 24L * 60L * 60L * 1000L
        val threeDaysAgo = todayNoon - 3L * 24L * 60L * 60L * 1000L
        val tenDaysAgo = todayNoon - 10L * 24L * 60L * 60L * 1000L

        val sessions = listOf(
            ChatSessionEntity(id = "1", title = "Today chat", updatedAt = now),
            ChatSessionEntity(id = "2", title = "Yesterday chat", updatedAt = yesterdayNoon),
            ChatSessionEntity(id = "3", title = "Week chat", updatedAt = threeDaysAgo),
            ChatSessionEntity(id = "4", title = "Old chat", updatedAt = tenDaysAgo)
        )

        val grouped = ChatViewModel.groupSessionsChronologically(sessions)
        assertEquals(4, grouped.size)
        assertEquals(HistoryGroup.TODAY, grouped[0].group)
        assertEquals(HistoryGroup.YESTERDAY, grouped[1].group)
        assertEquals(HistoryGroup.PREVIOUS_7_DAYS, grouped[2].group)
        assertEquals(HistoryGroup.OLDER, grouped[3].group)
    }

    @Test
    fun groupSessionsChronologically_placesPinnedChatsFirstAtTop() {
        val now = System.currentTimeMillis()
        val tenDaysAgo = now - 10L * 24L * 60L * 60L * 1000L

        val sessions = listOf(
            ChatSessionEntity(id = "pinned_old", title = "Pinned older", isPinned = true, updatedAt = tenDaysAgo),
            ChatSessionEntity(id = "recent", title = "Recent chat", isPinned = false, updatedAt = now)
        )

        val grouped = ChatViewModel.groupSessionsChronologically(sessions)
        assertEquals(2, grouped.size)
        assertEquals(HistoryGroup.PINNED, grouped[0].group)
        assertEquals("pinned_old", grouped[0].sessions.first().id)
        assertEquals(HistoryGroup.TODAY, grouped[1].group)
        assertEquals("recent", grouped[1].sessions.first().id)
    }

    @Test
    fun cleanMarkdownForSpeech_stripsCodeBlocksAndFormatting() {
        val raw = """
            ## Answer
            Here is **bold** `code` and a [link](https://example.com).
            ```python
            print("hello")
            ```
        """.trimIndent()

        val cleaned = VoiceController.cleanMarkdownForSpeech(raw)
        assertEquals("Answer Here is bold code and a link. Code snippet included.", cleaned)
    }

    @Test
    fun parseInlineMarkdown_attachesClickableUrlAnnotationsToMarkdownAndBareUrls() {
        val input = "Buy on [Amazon](https://www.amazon.com/dp/B09XS7JWHH) or watch https://www.youtube.com/watch?v=dQw4w9WgXcQ."
        val annotated = parseInlineMarkdown(
            text = input,
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        )

        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(2, links.size)
        assertEquals("https://www.amazon.com/dp/B09XS7JWHH", (links[0].item as LinkAnnotation.Url).url)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", (links[1].item as LinkAnnotation.Url).url)
    }

    @Test
    fun parseInlineMarkdown_preservesInstagramAndShoppingLinksWithQueryParams() {
        val input = "Check [Instagram](https://www.instagram.com/explore/tags/tech/) and https://www.flipkart.com/search?q=earbuds, today!"
        val annotated = parseInlineMarkdown(
            text = input,
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
            linkColor = Color.Blue
        )

        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(2, links.size)
        assertEquals("https://www.instagram.com/explore/tags/tech/", (links[0].item as LinkAnnotation.Url).url)
        assertEquals("https://www.flipkart.com/search?q=earbuds", (links[1].item as LinkAnnotation.Url).url)
    }

    @Test
    fun shouldEnableGoogleSearch_triggersOnlyOnWebShoppingAndSocialQueries() {
        assertFalse(GeminiChatService.shouldEnableGoogleSearch("Hello", emptyList()))
        assertFalse(GeminiChatService.shouldEnableGoogleSearch("Solve 2x + 5 = 15", emptyList()))
        assertFalse(GeminiChatService.shouldEnableGoogleSearch("Write Kotlin quicksort", emptyList()))
        assertFalse(
            GeminiChatService.shouldEnableGoogleSearch(
                "Where to buy this?",
                listOf(ChatAttachment(id = "1", localPath = "/tmp/a.jpg", mimeType = "image/jpeg", isVideo = false))
            )
        )

        assertTrue(GeminiChatService.shouldEnableGoogleSearch("Best wireless earbuds on Amazon under 2000", emptyList()))
        assertTrue(GeminiChatService.shouldEnableGoogleSearch("Give me YouTube tutorial links for Jetpack Compose", emptyList()))
        assertTrue(GeminiChatService.shouldEnableGoogleSearch("Find Instagram reels about UI design", emptyList()))
    }
}
