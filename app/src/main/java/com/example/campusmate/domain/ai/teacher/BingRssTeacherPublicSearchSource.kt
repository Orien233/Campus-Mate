package com.example.campusmate.domain.ai.teacher

import java.net.URLEncoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser

class BingRssTeacherPublicSearchSource(
    private val rssLoader: (String) -> Document = ::loadRssDocument
) : TeacherPublicSearchSource {
    override fun search(input: TeacherContactSearchInput): TeacherPublicSearchResponse {
        val query = buildList {
            add(input.teacherName.trim())
            input.organizationHint?.trim()?.takeIf(String::isNotBlank)?.let(::add)
            add(input.courseName.trim())
            add("教师 邮箱 联系方式")
        }.joinToString(" ")
        val requestUrl = "$BING_RSS_ENDPOINT?q=${URLEncoder.encode(query, Charsets.UTF_8.name())}&format=rss"
        val document = rssLoader(requestUrl)
        val seenUrls = mutableSetOf<String>()
        val results = document.select("rss > channel > item").asSequence().mapNotNull { item ->
            val title = normalizedText(item.selectFirst("title")?.text().orEmpty(), MAX_TITLE_CHARS)
            val rawUrl = item.selectFirst("link")?.text().orEmpty()
            val url = TeacherEvidencePolicy.normalizeHttpUrl(rawUrl) ?: return@mapNotNull null
            if (title.isBlank() || !seenUrls.add(url)) return@mapNotNull null
            val rawDescription = item.selectFirst("description")?.text().orEmpty()
            val snippet = normalizedText(Jsoup.parse(rawDescription).text(), MAX_SNIPPET_CHARS)
            val evidenceRef = TeacherEvidencePolicy.evidenceRefForUrl(url) ?: return@mapNotNull null
            TeacherPublicEvidence(
                evidenceRef = evidenceRef,
                title = title,
                url = url,
                snippet = snippet
            )
        }.take(MAX_RESULTS).toList()
        val warnings = if (results.isEmpty()) listOf("公开搜索未返回可用的教师信息") else emptyList()
        return TeacherPublicSearchResponse(results = results, warnings = warnings)
    }

    companion object {
        const val MAX_RESULTS = 6
        private const val BING_RSS_ENDPOINT = "https://www.bing.com/search"
        private const val MAX_RESPONSE_BYTES = 512 * 1024
        private const val TIMEOUT_MILLIS = 8_000
        private const val MAX_TITLE_CHARS = 240
        private const val MAX_SNIPPET_CHARS = 800
        private val WHITESPACE = Regex("""\s+""")

        private fun loadRssDocument(url: String): Document {
            require(url.startsWith("https://")) { "Teacher search endpoint must use HTTPS" }
            val response = Jsoup.connect(url)
                .userAgent("CampusMate/1.0 public-teacher-search")
                .timeout(TIMEOUT_MILLIS)
                .maxBodySize(MAX_RESPONSE_BYTES)
                // Do not forward the query to an unvalidated redirect destination.
                .followRedirects(false)
                .ignoreContentType(true)
                .parser(Parser.xmlParser())
                .execute()
            check(response.statusCode() == 200) { "Teacher search returned an unsuccessful status" }
            return response.parse()
        }

        private fun normalizedText(value: String, maxChars: Int): String {
            return value.trim().replace(WHITESPACE, " ").take(maxChars)
        }
    }
}
