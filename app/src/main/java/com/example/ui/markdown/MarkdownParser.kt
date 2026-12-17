package com.example.ui.markdown

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data class BulletItem(val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data class OrderedItem(val marker: String, val text: String, val indentLevel: Int = 0) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

object MarkdownParser {

    private val headingRegex = Regex("^(#{1,6})\\s+(.+)$")
    private val bulletRegex = Regex("^(\\s*)[-*+]\\s+(.+)$")
    private val orderedRegex = Regex("^(\\s*)(\\d+\\.)\\s+(.+)$")
    private val dividerRegex = Regex("^([-*_])\\1{2,}\\s*$")
    private val tableSeparatorRegex = Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?\\s*$")

    fun parse(markdown: String): List<MarkdownBlock> {
        if (markdown.isEmpty()) return emptyList()

        val lines = markdown.replace("\r\n", "\n").split("\n")
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // Skip blank lines
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block (supports unclosed blocks while streaming)
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    val codeLine = lines[i]
                    if (codeLine.trim().startsWith("```")) {
                        i++
                        break
                    }
                    codeLines.add(codeLine)
                    i++
                }
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // Horizontal divider
            if (dividerRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val text = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, text))
                i++
                continue
            }

            // Markdown table: header row + separator row + 0..N data rows
            if (trimmed.contains("|") && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (rowLine.isEmpty() || !rowLine.contains("|")) break
                    rows.add(splitTableRow(rowLine))
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers, rows))
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(MarkdownBlock.BlockQuote(quoteLines.joinToString("\n")))
                continue
            }

            // Bullet list item
            val bulletMatch = bulletRegex.matchEntire(line)
            if (bulletMatch != null) {
                val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3)
                blocks.add(MarkdownBlock.BulletItem(bulletMatch.groupValues[2], indent))
                i++
                continue
            }

            // Ordered list item
            val orderedMatch = orderedRegex.matchEntire(line)
            if (orderedMatch != null) {
                val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(3)
                val marker = orderedMatch.groupValues[2]
                val text = orderedMatch.groupValues[3]
                blocks.add(MarkdownBlock.OrderedItem(marker, text, indent))
                i++
                continue
            }

            // Paragraph (collect consecutive non-special lines)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val curTrimmed = cur.trim()
                if (curTrimmed.isEmpty() ||
                    curTrimmed.startsWith("```") ||
                    curTrimmed.startsWith(">") ||
                    dividerRegex.matches(curTrimmed) ||
                    headingRegex.matches(curTrimmed) ||
                    bulletRegex.matches(cur) ||
                    orderedRegex.matches(cur) ||
                    (curTrimmed.contains("|") && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                paraLines.add(curTrimmed)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString("\n")))
            }
        }

        return blocks
    }

    private fun splitTableRow(row: String): List<String> {
        var normalized = row.trim()
        if (normalized.startsWith("|")) normalized = normalized.drop(1)
        if (normalized.endsWith("|")) normalized = normalized.dropLast(1)
        return normalized.split("|").map { it.trim() }
    }
}
