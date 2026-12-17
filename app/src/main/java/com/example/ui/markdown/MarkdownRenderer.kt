package com.example.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAskMeColors

@Composable
fun MarkdownRenderer(
    markdown: String,
    modifier: Modifier = Modifier,
    showStreamingCursor: Boolean = false
) {
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }
    val askMeColors = LocalAskMeColors.current
    val textColor = MaterialTheme.colorScheme.onSurface
    val uriHandler = LocalUriHandler.current
    val openExternalUrl = remember(uriHandler) {
        { rawUrl: String ->
            val normalized = normalizeWebUrl(rawUrl)
            if (normalized != null) {
                runCatching { uriHandler.openUri(normalized) }
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            val isLast = index == blocks.lastIndex
            val cursorSuffix = if (showStreamingCursor && isLast) " ▍" else ""

            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.headlineMedium
                        2 -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    }
                    SelectionContainer {
                        Text(
                            text = parseInlineMarkdown(
                                text = block.text + cursorSuffix,
                                inlineCodeBg = askMeColors.inlineCodeBackground,
                                inlineCodeFg = askMeColors.inlineCodeText,
                                linkColor = askMeColors.accent,
                                onOpenUrl = openExternalUrl
                            ),
                            style = headingStyle.copy(color = textColor),
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else 6.dp)
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    CodeBlockCard(
                        language = block.language,
                        code = if (showStreamingCursor && isLast) block.code + "▍" else block.code
                    )
                }

                is MarkdownBlock.Table -> {
                    MarkdownTable(
                        block = block,
                        onOpenUrl = openExternalUrl
                    )
                }

                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(askMeColors.accent)
                        )
                        SelectionContainer {
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text + cursorSuffix,
                                    inlineCodeBg = askMeColors.inlineCodeBackground,
                                    inlineCodeFg = askMeColors.inlineCodeText,
                                    linkColor = askMeColors.accent,
                                    onOpenUrl = openExternalUrl
                                ),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontStyle = FontStyle.Italic
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 16 + 4).dp)
                    ) {
                        Text(
                            text = if (block.indentLevel % 2 == 0) "•" else "◦",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = askMeColors.accent,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.width(18.dp)
                        )
                        SelectionContainer {
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text + cursorSuffix,
                                    inlineCodeBg = askMeColors.inlineCodeBackground,
                                    inlineCodeFg = askMeColors.inlineCodeText,
                                    linkColor = askMeColors.accent,
                                    onOpenUrl = openExternalUrl
                                ),
                                style = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MarkdownBlock.OrderedItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 16 + 2).dp)
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = askMeColors.accent,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        SelectionContainer {
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text + cursorSuffix,
                                    inlineCodeBg = askMeColors.inlineCodeBackground,
                                    inlineCodeFg = askMeColors.inlineCodeText,
                                    linkColor = askMeColors.accent,
                                    onOpenUrl = openExternalUrl
                                ),
                                style = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = askMeColors.subtleBorder
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    SelectionContainer {
                        Text(
                            text = parseInlineMarkdown(
                                text = block.text + cursorSuffix,
                                inlineCodeBg = askMeColors.inlineCodeBackground,
                                inlineCodeFg = askMeColors.inlineCodeText,
                                linkColor = askMeColors.accent,
                                onOpenUrl = openExternalUrl
                            ),
                            style = MaterialTheme.typography.bodyLarge.copy(color = textColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    block: MarkdownBlock.Table,
    onOpenUrl: (String) -> Unit
) {
    val askMeColors = LocalAskMeColors.current
    val columnCount = maxOf(
        block.headers.size,
        block.rows.maxOfOrNull { it.size } ?: 0
    ).coerceAtLeast(1)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, askMeColors.subtleBorder, RoundedCornerShape(12.dp))
            .horizontalScroll(rememberScrollState())
    ) {
        Column {
            // Header row
            Row(modifier = Modifier.background(askMeColors.tableHeaderBackground)) {
                for (c in 0 until columnCount) {
                    val cellText = block.headers.getOrElse(c) { "" }
                    Box(
                        modifier = Modifier
                            .width(136.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = parseInlineMarkdown(
                                text = cellText,
                                inlineCodeBg = askMeColors.inlineCodeBackground,
                                inlineCodeFg = askMeColors.inlineCodeText,
                                linkColor = askMeColors.accent,
                                onOpenUrl = onOpenUrl
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }
            }
            HorizontalDivider(color = askMeColors.subtleBorder)

            block.rows.forEachIndexed { rIndex, row ->
                Row {
                    for (c in 0 until columnCount) {
                        val cellText = row.getOrElse(c) { "" }
                        Box(
                            modifier = Modifier
                                .width(136.dp)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = parseInlineMarkdown(
                                    text = cellText,
                                    inlineCodeBg = askMeColors.inlineCodeBackground,
                                    inlineCodeFg = askMeColors.inlineCodeText,
                                    linkColor = askMeColors.accent,
                                    onOpenUrl = onOpenUrl
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }
                if (rIndex < block.rows.lastIndex) {
                    HorizontalDivider(color = askMeColors.subtleBorder.copy(alpha = 0.6f))
                }
            }
        }
    }
}

private val BARE_URL_PREFIX_REGEX = Regex("^https?://[^\\s<>\\[\\]()\"']+")

private fun normalizeWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    val withScheme = when {
        trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
        trimmed.startsWith("www.", ignoreCase = true) -> "https://$trimmed"
        else -> return null
    }
    return withScheme
}

fun parseInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    onOpenUrl: ((String) -> Unit)? = null
): AnnotatedString {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            textDecoration = TextDecoration.Underline,
            fontWeight = FontWeight.Medium
        )
    )
    return buildAnnotatedString {
        var i = 0
        val len = text.length
        while (i < len) {
            // Inline code `...`
            if (text[i] == '`') {
                val close = text.indexOf('`', i + 1)
                if (close != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.5.sp,
                            background = inlineCodeBg,
                            color = inlineCodeFg
                        )
                    ) {
                        append(" ${text.substring(i + 1, close)} ")
                    }
                    i = close + 1
                    continue
                }
            }

            // Bold **...** or __...__
            if ((text.startsWith("**", i) || text.startsWith("__", i))) {
                val delimiter = text.substring(i, i + 2)
                val close = text.indexOf(delimiter, i + 2)
                if (close != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, close))
                    }
                    i = close + 2
                    continue
                }
            }

            // Strikethrough ~~...~~
            if (text.startsWith("~~", i)) {
                val close = text.indexOf("~~", i + 2)
                if (close != -1) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(text.substring(i + 2, close))
                    }
                    i = close + 2
                    continue
                }
            }

            // Italic *...* or _..._
            if (text[i] == '*' || text[i] == '_') {
                val delimiter = text[i]
                val close = text.indexOf(delimiter, i + 1)
                if (close != -1 && close > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, close))
                    }
                    i = close + 1
                    continue
                }
            }

            // Markdown link [label](url)
            if (text[i] == '[') {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        val label = text.substring(i + 1, closeBracket)
                        val rawUrl = text.substring(closeBracket + 2, closeParen)
                        val safeUrl = normalizeWebUrl(rawUrl)
                        if (safeUrl != null) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = safeUrl,
                                    styles = linkStyles,
                                    linkInteractionListener = onOpenUrl?.let { opener ->
                                        LinkInteractionListener { opener(safeUrl) }
                                    }
                                )
                            ) {
                                append(label)
                            }
                        } else {
                            withStyle(linkStyles.style ?: SpanStyle(color = linkColor)) {
                                append(label)
                            }
                        }
                        i = closeParen + 1
                        continue
                    }
                }
            }

            // Bare URL https://... or http://...
            if (text.startsWith("https://", i, ignoreCase = true) ||
                text.startsWith("http://", i, ignoreCase = true)
            ) {
                val match = BARE_URL_PREFIX_REGEX.find(text.substring(i))
                if (match != null) {
                    val rawMatch = match.value.trimEnd('.', ',', ';', ':', '!', '?')
                    val safeUrl = normalizeWebUrl(rawMatch)
                    if (safeUrl != null) {
                        withLink(
                            LinkAnnotation.Url(
                                url = safeUrl,
                                styles = linkStyles,
                                linkInteractionListener = onOpenUrl?.let { opener ->
                                    LinkInteractionListener { opener(safeUrl) }
                                }
                            )
                        ) {
                            append(rawMatch)
                        }
                        i += rawMatch.length
                        continue
                    }
                }
            }

            append(text[i])
            i++
        }
    }
}
