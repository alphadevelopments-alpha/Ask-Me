package com.example.data.ai

import com.example.data.local.ChatSourceLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WebSearchResult(
    val title: String,
    val snippet: String,
    val url: String
)

object FreeWebSearchClient {

    private const val TIMEOUT_MS = 3_500L
    private const val CONNECT_TIMEOUT_MS = 2_500
    private const val READ_TIMEOUT_MS = 2_500
    private const val MAX_RESULTS = 5

    suspend fun search(query: String): List<WebSearchResult> {
        val cleanedQuery = query.trim().replace(Regex("\\s+"), " ").take(160)
        if (cleanedQuery.isBlank()) return emptyList()

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(TIMEOUT_MS) {
                coroutineScope {
                    val ddgDeferred = async { fetchDuckDuckGo(cleanedQuery) }
                    val wikiDeferred = async { fetchWikipedia(cleanedQuery) }

                    val combined = linkedMapOf<String, WebSearchResult>()
                    for (item in ddgDeferred.await() + wikiDeferred.await()) {
                        if (item.url.startsWith("https://") || item.url.startsWith("http://")) {
                            combined.putIfAbsent(item.url, item)
                        }
                        if (combined.size >= MAX_RESULTS) break
                    }
                    combined.values.toList()
                }
            }.orEmpty()
        }
    }

    private fun fetchDuckDuckGo(query: String): List<WebSearchResult> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val endpoint = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1&t=AskMeApp"
        val body = httpGet(endpoint) ?: return emptyList()
        parseDuckDuckGoJson(body)
    }.getOrDefault(emptyList())

    private fun fetchWikipedia(query: String): List<WebSearchResult> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val endpoint = "https://en.wikipedia.org/w/api.php?action=query&list=search&srlimit=3&srprop=snippet&format=json&utf8=1&srsearch=$encoded"
        val body = httpGet(endpoint) ?: return emptyList()
        parseWikipediaJson(body)
    }.getOrDefault(emptyList())

    internal fun parseDuckDuckGoJson(jsonText: String): List<WebSearchResult> {
        val results = mutableListOf<WebSearchResult>()
        val root = JSONObject(jsonText)

        val abstractText = root.optString("AbstractText").trim()
        val abstractUrl = root.optString("AbstractURL").trim()
        val heading = root.optString("Heading").trim()
        if (abstractText.isNotEmpty() && abstractUrl.isNotEmpty()) {
            results.add(
                WebSearchResult(
                    title = heading.ifEmpty { "DuckDuckGo Summary" },
                    snippet = abstractText,
                    url = abstractUrl
                )
            )
        }

        val related = root.optJSONArray("RelatedTopics") ?: JSONArray()
        for (i in 0 until related.length()) {
            if (results.size >= MAX_RESULTS) break
            val item = related.optJSONObject(i) ?: continue
            val nestedTopics = item.optJSONArray("Topics")
            if (nestedTopics != null) {
                for (j in 0 until nestedTopics.length()) {
                    if (results.size >= MAX_RESULTS) break
                    extractTopicResult(nestedTopics.optJSONObject(j))?.let { results.add(it) }
                }
            } else {
                extractTopicResult(item)?.let { results.add(it) }
            }
        }
        return results
    }

    private fun extractTopicResult(obj: JSONObject?): WebSearchResult? {
        if (obj == null) return null
        val text = obj.optString("Text").trim()
        val url = obj.optString("FirstURL").trim()
        if (text.isEmpty() || url.isEmpty()) return null
        val title = text.substringBefore(" - ").take(60).ifBlank { "Web Result" }
        return WebSearchResult(title = title, snippet = text, url = url)
    }

    internal fun parseWikipediaJson(jsonText: String): List<WebSearchResult> {
        val results = mutableListOf<WebSearchResult>()
        val root = JSONObject(jsonText)
        val searchArray = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        for (i in 0 until searchArray.length()) {
            val item = searchArray.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            if (title.isEmpty()) continue
            val snippet = stripHtml(item.optString("snippet"))
            val urlTitle = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
            results.add(
                WebSearchResult(
                    title = "$title - Wikipedia",
                    snippet = snippet.ifEmpty { title },
                    url = "https://en.wikipedia.org/wiki/$urlTitle"
                )
            )
        }
        return results
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "AskMeAndroidApp/1.0 (https://github.com/alphadevelopments-alpha/Ask-Me)")
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    fun toSourceLinks(results: List<WebSearchResult>): List<ChatSourceLink> {
        return results.map { ChatSourceLink(title = it.title, url = it.url) }
    }
}
