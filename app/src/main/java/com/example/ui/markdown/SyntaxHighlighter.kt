package com.example.ui.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.example.ui.theme.CodeBlockText
import com.example.ui.theme.CodeComment
import com.example.ui.theme.CodeFunction
import com.example.ui.theme.CodeKeyword
import com.example.ui.theme.CodeNumber
import com.example.ui.theme.CodeString
import com.example.ui.theme.CodeType

object SyntaxHighlighter {

    private val commonKeywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data",
        "override", "private", "public", "protected", "internal", "open", "abstract",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "import", "package", "as", "is", "in",
        "true", "false", "null", "None", "True", "False", "def", "lambda", "async",
        "await", "yield", "from", "with", "pass", "raise", "global", "nonlocal",
        "function", "const", "let", "export", "default", "switch", "case", "new",
        "this", "super", "extends", "implements", "static", "void", "struct",
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET",
        "DELETE", "JOIN", "INNER", "LEFT", "RIGHT", "ON", "GROUP", "BY", "ORDER",
        "ASC", "DESC", "LIMIT", "AS", "AND", "OR", "NOT", "NULL", "CREATE", "TABLE",
        "select", "from", "where", "insert", "into", "values", "update", "set",
        "delete", "join", "inner", "left", "right", "on", "group", "by", "order",
        "asc", "desc", "limit", "as", "and", "or", "not", "null", "create", "table",
        "suspend", "companion", "lateinit", "by", "lazy", "elif", "self", "print"
    )

    private val typeKeywords = setOf(
        "String", "Int", "Long", "Double", "Float", "Boolean", "Unit", "Any", "List",
        "Map", "Set", "MutableList", "Flow", "StateFlow", "int", "float", "str", "bool",
        "dict", "list", "tuple", "set", "void", "char", "double", "boolean", "Promise",
        "Array", "Object", "Number", "VARCHAR", "INTEGER", "TEXT", "BOOLEAN", "TIMESTAMP"
    )

    fun highlight(code: String, language: String): AnnotatedString {
        val lang = language.lowercase().trim()
        val hashCommentLang = lang in setOf("python", "py", "bash", "sh", "shell", "yaml", "yml", "ruby", "r")
        val sqlCommentLang = lang == "sql"

        return buildAnnotatedString {
            var i = 0
            val len = code.length
            while (i < len) {
                val c = code[i]

                // Line comments: // or # or --
                if ((c == '/' && i + 1 < len && code[i + 1] == '/') ||
                    (hashCommentLang && c == '#') ||
                    (sqlCommentLang && c == '-' && i + 1 < len && code[i + 1] == '-')
                ) {
                    val end = code.indexOf('\n', i).let { if (it == -1) len else it }
                    withStyle(SpanStyle(color = CodeComment, fontStyle = FontStyle.Italic)) {
                        append(code.substring(i, end))
                    }
                    i = end
                    continue
                }

                // Block comments: /* ... */
                if (c == '/' && i + 1 < len && code[i + 1] == '*') {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close == -1) len else close + 2
                    withStyle(SpanStyle(color = CodeComment, fontStyle = FontStyle.Italic)) {
                        append(code.substring(i, end))
                    }
                    i = end
                    continue
                }

                // Strings: "...", '...', `...`
                if (c == '"' || c == '\'' || c == '`') {
                    val quote = c
                    var end = i + 1
                    while (end < len) {
                        val ch = code[end]
                        if (ch == '\\' && end + 1 < len) {
                            end += 2
                            continue
                        }
                        if (ch == quote) {
                            end++
                            break
                        }
                        if (ch == '\n') break
                        end++
                    }
                    withStyle(SpanStyle(color = CodeString)) {
                        append(code.substring(i, end))
                    }
                    i = end
                    continue
                }

                // Annotations / Decorators: @Composable, @Entity
                if (c == '@' && i + 1 < len && code[i + 1].isLetter()) {
                    var end = i + 1
                    while (end < len && (code[end].isLetterOrDigit() || code[end] == '_')) {
                        end++
                    }
                    withStyle(SpanStyle(color = CodeType)) {
                        append(code.substring(i, end))
                    }
                    i = end
                    continue
                }

                // Numbers
                if (c.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit())) {
                    var end = i + 1
                    while (end < len && (code[end].isLetterOrDigit() || code[end] == '.' || code[end] == '_')) {
                        end++
                    }
                    withStyle(SpanStyle(color = CodeNumber)) {
                        append(code.substring(i, end))
                    }
                    i = end
                    continue
                }

                // Identifiers / Keywords / Types / Functions
                if (c.isLetter() || c == '_') {
                    var end = i + 1
                    while (end < len && (code[end].isLetterOrDigit() || code[end] == '_')) {
                        end++
                    }
                    val token = code.substring(i, end)
                    val nextNonSpace = code.getOrNull(end)
                    val style = when {
                        token in commonKeywords -> SpanStyle(color = CodeKeyword, fontWeight = FontWeight.Medium)
                        token in typeKeywords || (token.first().isUpperCase() && token.any { it.isLowerCase() }) ->
                            SpanStyle(color = CodeType)
                        nextNonSpace == '(' -> SpanStyle(color = CodeFunction)
                        else -> SpanStyle(color = CodeBlockText)
                    }
                    withStyle(style) {
                        append(token)
                    }
                    i = end
                    continue
                }

                withStyle(SpanStyle(color = CodeBlockText)) {
                    append(c)
                }
                i++
            }
        }
    }
}
