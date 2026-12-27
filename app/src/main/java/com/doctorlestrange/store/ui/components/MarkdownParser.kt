package com.doctorlestrange.store.ui.components

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class TableAlign {
    START,
    CENTER,
    END
}

enum class CalloutKind(val label: String) {
    NOTE("Note"),
    TIP("Tip"),
    IMPORTANT("Important"),
    WARNING("Warning"),
    CAUTION("Caution")
}

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Quote(val text: String, val callout: CalloutKind? = null) : MdBlock
    data class Bullet(val marker: String, val text: String, val indentLevel: Int = 0) : MdBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlign>,
        val rows: List<List<String>>,
        val hasHeaderRow: Boolean = true
    ) : MdBlock
    data class Details(
        val summary: String,
        val children: List<MdBlock>,
        val initiallyOpen: Boolean = false
    ) : MdBlock
    data object Rule : MdBlock
}

private const val MAX_BLOCK_DEPTH = 6
private const val MAX_COLSPAN = 12

private val REGEX_HR = Regex("^([-*_])(\\s*\\1){2,}$")
private val REGEX_SETEXT_H1 = Regex("^=+\\s*$")
private val REGEX_SETEXT_H2 = Regex("^-+\\s*$")
private val REGEX_HEADING = Regex("^(#{1,6})\\s+(.+)$")
private val REGEX_BULLET = Regex("^(\\s*)[-*+]\\s+(.+)$")
private val REGEX_NUMBERED = Regex("^(\\s*)(\\d+)\\.\\s+(.+)$")
private val REGEX_IMAGE_ONLY = Regex("^!\\[([^]]*)]\\([^)]+\\)$")
private val REGEX_LINKED_IMAGE_ONLY = Regex("^\\[!\\[([^]]*)]\\([^)]+\\)]\\([^)]+\\)$")
private val REGEX_AUTOLINK = Regex("<(https?://[^\\s>]+)>", RegexOption.IGNORE_CASE)
private val REGEX_BR_TAG = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val REGEX_HTML_TAG = Regex("</?[a-zA-Z][a-zA-Z0-9-]*(?:\\s+[^<>]*)?/?>")
private val REGEX_HTML_COMMENT = Regex("<!--.*?-->")
private val REGEX_CALLOUT = Regex("^\\[!((?:NOTE|TIP|IMPORTANT|WARNING|CAUTION))]\\s*$", RegexOption.IGNORE_CASE)
private val REGEX_DELIM_CELL = Regex("^:?-{1,}:?$")

private val REGEX_OPEN_TABLE = Regex("^<table\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_DETAILS = Regex("^<details\\b([^>]*)>", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_PRE = Regex("^<pre\\b([^>]*)>", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_BLOCKQUOTE = Regex("^<blockquote\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_LIST = Regex("^<(ul|ol)\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_HTML_HEADING = Regex("^<h([1-6])\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_HTML_PARA = Regex("^<p\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_HTML_HR = Regex("^<hr\\b[^>]*/?>\\s*$", RegexOption.IGNORE_CASE)
private val REGEX_HTML_CAPTION = Regex("<caption\\b[^>]*>(.*?)</caption>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_HTML_SUMMARY = Regex("<summary\\b[^>]*>(.*?)</summary>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_HTML_THEAD = Regex("<thead\\b[^>]*>(.*?)</thead>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_HTML_TBODY = Regex("<t(?:body|foot)\\b[^>]*>(.*?)</t(?:body|foot)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_HTML_CODE_WRAPPER = Regex("^\\s*<code\\b([^>]*)>(.*)</code>\\s*$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_CODE_LANG_CLASS = Regex("""class\s*=\s*["'][^"']*(?:language|lang)-([A-Za-z0-9_+#-]+)[^"']*["']""", RegexOption.IGNORE_CASE)
private val REGEX_ALIGN_ATTR = Regex("""\balign\s*=\s*["']?(left|center|right|start|end)["']?""", RegexOption.IGNORE_CASE)
private val REGEX_TEXT_ALIGN_STYLE = Regex("""text-align\s*:\s*(left|center|right|start|end)""", RegexOption.IGNORE_CASE)
private val REGEX_COLSPAN_ATTR = Regex("""\bcolspan\s*=\s*["']?(\d+)["']?""", RegexOption.IGNORE_CASE)
private val REGEX_OPEN_ATTR = Regex("""\bopen(?:\s*=\s*["']?(?:open|true|)["']?)?(?=\s|/?>|$)""", RegexOption.IGNORE_CASE)

private val REGEX_INLINE_ANCHOR = Regex(
    """<a\b([^>]*)>(.*?)</a>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val REGEX_HREF_ATTR = Regex("""\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""", RegexOption.IGNORE_CASE)
private val REGEX_INLINE_IMG = Regex("""<img\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
private val REGEX_IMG_SRC_ATTR = Regex("""\bsrc\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""", RegexOption.IGNORE_CASE)
private val REGEX_IMG_ALT_ATTR = Regex("""\balt\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""", RegexOption.IGNORE_CASE)
private val REGEX_INLINE_BOLD = Regex("""<(b|strong)\b[^>]*>(.*?)</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_INLINE_ITALIC = Regex("""<(i|em)\b[^>]*>(.*?)</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_INLINE_STRIKE = Regex("""<(s|del|strike)\b[^>]*>(.*?)</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_INLINE_CODE = Regex("""<(code|kbd|tt)\b[^>]*>(.*?)</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val REGEX_NUMERIC_ENTITY = Regex("""&#(x[0-9a-fA-F]+|\d+);""")
private val REGEX_TAG_OPEN_TOKEN = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9-]*)\b([^>]*)>""")
private val REGEX_NESTED_LIST_OPEN = Regex("<(ul|ol)\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_CELL_LI_OPEN = Regex("<li\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_CELL_LI_CLOSE = Regex("</li>", RegexOption.IGNORE_CASE)
private val REGEX_CELL_P_BREAK = Regex("</p>\\s*<p\\b[^>]*>", RegexOption.IGNORE_CASE)
private val REGEX_CELL_TR_CLOSE = Regex("</tr>", RegexOption.IGNORE_CASE)
private val REGEX_CELL_TDH_CLOSE = Regex("</t[dh]>", RegexOption.IGNORE_CASE)
private val REGEX_HORIZONTAL_WS = Regex("[ \\t]+")
private val openTagRegexCache = ConcurrentHashMap<String, Regex>()

private fun openTagRegex(lowerTag: String): Regex =
    openTagRegexCache.getOrPut(lowerTag) {
        Regex("<$lowerTag\\b[^>]*>", RegexOption.IGNORE_CASE)
    }

private val PURE_WRAPPER_TAG_PREFIXES = listOf(
    "<div", "</div",
    "<center", "</center",
    "<picture", "</picture",
    "<source",
    "<align", "</align",
    "<section", "</section",
    "<article", "</article",
    "<main", "</main",
    "<header", "</header",
    "<footer", "</footer",
    "<nav", "</nav",
    "<figure", "</figure",
    "<figcaption", "</figcaption",
    "<span", "</span",
    "<br",
    "</p>",
    "</table", "</thead", "</tbody", "</tfoot", "</tr", "</td", "</th",
    "</details", "</summary",
    "</ul", "</ol", "</li",
    "</blockquote", "</pre"
)

private val BADGE_HOST_TOKENS = listOf("shields.io", "badgen.net", "codecov.io", "travis-ci.", "circleci.com", "github.com/badges")

internal fun parseMarkdownBlocks(raw: String, depth: Int = 0): List<MdBlock> {
    if (depth > MAX_BLOCK_DEPTH) return emptyList()
    val blocks = mutableListOf<MdBlock>()
    val lines = raw.replace("\r\n", "\n").replace("\r", "\n").lines()
    var i = 0
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            val text = paragraphBuffer.joinToString(" ").trim()
            if (text.isNotEmpty()) {
                blocks += MdBlock.Paragraph(text)
            }
            paragraphBuffer.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // Fenced code block (support 3+ backticks or tildes per GFM)
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            flushParagraph()
            val fenceChar = trimmed[0]
            val fenceLen = trimmed.takeWhile { it == fenceChar }.length
            val lang = trimmed.substring(fenceLen).trim().substringBefore(' ')
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size) {
                val curTrimmed = lines[i].trim()
                if (curTrimmed.startsWith(fenceChar.toString().repeat(fenceLen)) &&
                    curTrimmed.substring(fenceLen).all { it == fenceChar || it.isWhitespace() }
                ) {
                    i++
                    break
                }
                codeLines += lines[i]
                i++
            }
            blocks += MdBlock.CodeBlock(lang, codeLines.joinToString("\n"))
            continue
        }

        // Multiline HTML comment block (e.g. GitHub README metadata/badges comments)
        if (trimmed.startsWith("<!--")) {
            flushParagraph()
            if (!trimmed.contains("-->")) {
                i++
                while (i < lines.size && !lines[i].contains("-->")) {
                    i++
                }
            }
            i++
            continue
        }

        // Blank line
        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        // Setext headings (preceded immediately by paragraph lines, not after blank line)
        if (paragraphBuffer.isNotEmpty() &&
            (REGEX_SETEXT_H1.matches(trimmed) || REGEX_SETEXT_H2.matches(trimmed))
        ) {
            val headingText = paragraphBuffer.joinToString(" ").trim()
            paragraphBuffer.clear()
            if (headingText.isNotEmpty()) {
                val level = if (trimmed.startsWith("=")) 1 else 2
                blocks += MdBlock.Heading(level, headingText)
            }
            i++
            continue
        }

        // GFM table: header row + delimiter row (with matching column counts)
        if (i + 1 < lines.size && isTableStart(trimmed, lines[i + 1].trim())) {
            flushParagraph()
            val headers = splitTableRow(trimmed).map { cleanTableCell(it) }
            val alignments = parseTableAlignments(lines[i + 1].trim())
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size) {
                val rowLine = lines[i].trim()
                if (rowLine.isEmpty() ||
                    rowLine.startsWith("```") ||
                    rowLine.startsWith("~~~") ||
                    rowLine.startsWith(">") ||
                    REGEX_HEADING.matches(rowLine) ||
                    REGEX_HR.matches(rowLine) ||
                    !containsUnescapedPipe(rowLine)
                ) {
                    break
                }
                val rawCells = splitTableRow(rowLine)
                val normalized = List(headers.size) { colIdx ->
                    if (colIdx < rawCells.size) cleanTableCell(rawCells[colIdx]) else ""
                }
                rows += normalized
                i++
            }
            blocks += MdBlock.Table(headers = headers, alignments = alignments, rows = rows, hasHeaderRow = true)
            continue
        }

        // HTML <table> ... </table> (single-line or multi-line, nested-safe)
        if (REGEX_OPEN_TABLE.containsMatchIn(trimmed)) {
            flushParagraph()
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, "table")
            blocks += parseHtmlTableBlocks(htmlBlock)
            i = nextIdx
            continue
        }

        // HTML <details> ... </details> (interactive collapsible card, supports nesting)
        if (REGEX_OPEN_DETAILS.containsMatchIn(trimmed)) {
            flushParagraph()
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, "details")
            val detailsBlock = parseHtmlDetailsBlock(htmlBlock, depth + 1)
            if (detailsBlock != null) {
                blocks += detailsBlock
            }
            i = nextIdx
            continue
        }

        // HTML <pre> ... </pre>
        if (REGEX_OPEN_PRE.containsMatchIn(trimmed)) {
            flushParagraph()
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, "pre")
            val preBlock = parseHtmlPreBlock(htmlBlock)
            if (preBlock != null) {
                blocks += preBlock
            }
            i = nextIdx
            continue
        }

        // HTML <ul> / <ol> ... </ul> / </ol>
        val openListMatch = REGEX_OPEN_LIST.find(trimmed)
        if (openListMatch != null) {
            flushParagraph()
            val listTag = openListMatch.groupValues[1].lowercase(Locale.ROOT)
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, listTag)
            blocks += parseHtmlListBlocks(htmlBlock, isOrdered = listTag == "ol")
            i = nextIdx
            continue
        }

        // HTML <blockquote> ... </blockquote>
        if (REGEX_OPEN_BLOCKQUOTE.containsMatchIn(trimmed)) {
            flushParagraph()
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, "blockquote")
            val inner = extractTagInnerContent(htmlBlock, "blockquote")
            val quoteText = cleanHtmlBlockText(inner)
            if (quoteText.isNotEmpty()) {
                blocks += MdBlock.Quote(text = quoteText)
            }
            i = nextIdx
            continue
        }

        // HTML <hr> / <hr/>
        if (REGEX_HTML_HR.matches(trimmed)) {
            flushParagraph()
            blocks += MdBlock.Rule
            i++
            continue
        }

        // HTML <h1>..<h6> (single-line or multi-line)
        val openHeadingMatch = REGEX_OPEN_HTML_HEADING.find(trimmed)
        if (openHeadingMatch != null) {
            flushParagraph()
            val level = openHeadingMatch.groupValues[1].toIntOrNull() ?: 2
            val tagName = "h$level"
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, tagName)
            val inner = extractTagInnerContent(htmlBlock, tagName)
            val text = cleanMarkdownLine(inner)
            if (text.isNotEmpty()) {
                blocks += MdBlock.Heading(level, text)
            }
            i = nextIdx
            continue
        }

        // HTML <p> ... </p> (single-line or multi-line — preserves text & links, skips pure badges)
        if (REGEX_OPEN_HTML_PARA.containsMatchIn(trimmed)) {
            flushParagraph()
            val (htmlBlock, nextIdx) = collectBalancedHtmlBlock(lines, i, "p")
            val inner = extractTagInnerContent(htmlBlock, "p")
            val text = cleanHtmlBlockText(inner)
            if (text.isNotEmpty()) {
                blocks += MdBlock.Paragraph(text)
            }
            i = nextIdx
            continue
        }

        // Pure standalone HTML wrapper / badge / image lines
        val lowerTrimmed = trimmed.lowercase(Locale.ROOT)
        if (lowerTrimmed.startsWith("<img") ||
            (lowerTrimmed.startsWith("<a ") && lowerTrimmed.contains("<img") && !hasVisibleTextOutsideBadge(trimmed))
        ) {
            flushParagraph()
            i++
            continue
        }

        // Layout wrappers that may carry inner text on the same line (e.g., <div align="center"><b>Title</b></div>)
        if (PURE_WRAPPER_TAG_PREFIXES.any { lowerTrimmed.startsWith(it) }) {
            flushParagraph()
            val strippedLine = cleanMarkdownLine(trimmed)
            if (strippedLine.isNotEmpty()) {
                // Only emit if the line had actual visible content beyond wrapper tags/images
                if (lowerTrimmed.startsWith("<div") || lowerTrimmed.startsWith("<center") || lowerTrimmed.startsWith("<span")) {
                    paragraphBuffer += strippedLine
                }
            }
            i++
            continue
        }

        // Horizontal rule
        if (REGEX_HR.matches(trimmed)) {
            flushParagraph()
            blocks += MdBlock.Rule
            i++
            continue
        }

        // ATX Headings (# through ######)
        val headingMatch = REGEX_HEADING.find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length
            val text = cleanMarkdownLine(headingMatch.groupValues[2]).trimEnd('#').trim()
            if (text.isNotEmpty()) blocks += MdBlock.Heading(level, text)
            i++
            continue
        }

        // Blockquote (group consecutive '>' lines and recognize GitHub [!NOTE]/[!WARNING] callouts)
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size) {
                val qTrim = lines[i].trim()
                if (!qTrim.startsWith(">")) break
                quoteLines += qTrim.removePrefix(">").trim()
                i++
            }
            val firstLine = quoteLines.firstOrNull().orEmpty()
            val calloutMatch = REGEX_CALLOUT.find(firstLine)
            val callout = calloutMatch?.let { m ->
                CalloutKind.entries.firstOrNull { it.name.equals(m.groupValues[1], ignoreCase = true) }
            }
            val bodyLines = if (callout != null) quoteLines.drop(1) else quoteLines
            val quoteBody = bodyLines
                .map { cleanMarkdownLine(it) }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            if (quoteBody.isNotEmpty() || callout != null) {
                blocks += MdBlock.Quote(text = quoteBody, callout = callout)
            }
            continue
        }

        // Bullet / task list (preserving nesting via leading whitespace)
        val bulletMatch = REGEX_BULLET.find(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indentSpaces = bulletMatch.groupValues[1].replace("\t", "  ").length
            val indentLevel = (indentSpaces / 2).coerceIn(0, 4)
            var body = bulletMatch.groupValues[2]
            var marker = if (indentLevel == 0) "•" else "◦"
            when {
                body.startsWith("[x] ") || body.startsWith("[X] ") -> {
                    marker = "✓"
                    body = body.drop(4)
                }
                body.startsWith("[ ] ") -> {
                    marker = "○"
                    body = body.drop(4)
                }
            }
            blocks += MdBlock.Bullet(marker = marker, text = cleanMarkdownLine(body), indentLevel = indentLevel)
            i++
            continue
        }

        // Numbered list
        val numMatch = REGEX_NUMBERED.find(line)
        if (numMatch != null) {
            flushParagraph()
            val indentSpaces = numMatch.groupValues[1].replace("\t", "  ").length
            val indentLevel = (indentSpaces / 2).coerceIn(0, 4)
            blocks += MdBlock.Bullet(
                marker = "${numMatch.groupValues[2]}.",
                text = cleanMarkdownLine(numMatch.groupValues[3]),
                indentLevel = indentLevel
            )
            i++
            continue
        }

        // Standalone badge / image markdown
        if (REGEX_IMAGE_ONLY.matches(trimmed) || REGEX_LINKED_IMAGE_ONLY.matches(trimmed)) {
            i++
            continue
        }

        val cleaned = cleanMarkdownLine(trimmed)
        if (cleaned.isNotEmpty()) {
            paragraphBuffer += cleaned
        }
        i++
    }
    flushParagraph()
    return blocks
}

private fun hasVisibleTextOutsideBadge(html: String): Boolean {
    val withoutImgs = REGEX_INLINE_IMG.replace(html, "")
    val plain = REGEX_HTML_TAG.replace(withoutImgs, "").trim()
    return plain.isNotEmpty()
}

/**
 * Collects lines starting at [startIndex] until the balanced closing `</[tagName]>` tag is seen.
 * Safely handles single-line blocks (`<table>...</table>`), nested same-name tags, and unclosed tags.
 */
private fun collectBalancedHtmlBlock(
    lines: List<String>,
    startIndex: Int,
    tagName: String
): Pair<String, Int> {
    val sb = StringBuilder()
    var depth = 0
    var i = startIndex
    val lowerTag = tagName.lowercase(Locale.ROOT)
    while (i < lines.size) {
        val line = lines[i]
        if (sb.isNotEmpty()) sb.append('\n')
        sb.append(line)

        for (match in REGEX_TAG_OPEN_TOKEN.findAll(line)) {
            val isClosing = match.groupValues[1] == "/"
            val name = match.groupValues[2].lowercase(Locale.ROOT)
            val attrs = match.groupValues[3]
            val isSelfClosing = attrs.trimEnd().endsWith("/")
            if (name == lowerTag && !isSelfClosing) {
                if (isClosing) {
                    depth--
                } else {
                    depth++
                }
            }
        }
        i++
        if (depth <= 0) break
    }
    return sb.toString() to i
}

private fun extractTagInnerContent(html: String, tagName: String): String {
    val lowerTag = tagName.lowercase(Locale.ROOT)
    val openMatch = openTagRegex(lowerTag).find(html) ?: return html
    val contentStart = openMatch.range.last + 1
    var depth = 1
    var closeStart = html.length
    for (match in REGEX_TAG_OPEN_TOKEN.findAll(html, startIndex = contentStart)) {
        val isClosing = match.groupValues[1] == "/"
        val name = match.groupValues[2].lowercase(Locale.ROOT)
        val isSelfClosing = match.groupValues[3].trimEnd().endsWith("/")
        if (name == lowerTag && !isSelfClosing) {
            if (isClosing) {
                depth--
                if (depth == 0) {
                    closeStart = match.range.first
                    break
                }
            } else {
                depth++
            }
        }
    }
    return if (contentStart <= closeStart) html.substring(contentStart, closeStart) else ""
}

private fun parseHtmlTableBlocks(tableHtml: String): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    val inner = extractTagInnerContent(tableHtml, "table")

    // Extract optional <caption>
    val captionMatch = REGEX_HTML_CAPTION.find(inner)
    val captionText = captionMatch?.let { cleanHtmlTableCell(it.groupValues[1]) }.orEmpty()
    val withoutCaption = if (captionMatch != null) inner.removeRange(captionMatch.range) else inner

    val headerRows = mutableListOf<List<HtmlTableCell>>()
    val bodyRows = mutableListOf<List<HtmlTableCell>>()

    val theadMatches = REGEX_HTML_THEAD.findAll(withoutCaption).toList()
    if (theadMatches.isNotEmpty()) {
        for (m in theadMatches) {
            headerRows += parseHtmlTableRows(m.groupValues[1])
        }
        val tbodyMatches = REGEX_HTML_TBODY.findAll(withoutCaption).toList()
        if (tbodyMatches.isNotEmpty()) {
            for (m in tbodyMatches) {
                bodyRows += parseHtmlTableRows(m.groupValues[1])
            }
        } else {
            val remainder = REGEX_HTML_THEAD.replace(withoutCaption, "")
            bodyRows += parseHtmlTableRows(remainder)
        }
    } else {
        val allRows = parseHtmlTableRows(withoutCaption)
        if (allRows.isNotEmpty() && allRows.first().all { it.isHeader }) {
            headerRows += allRows.first()
            bodyRows += allRows.drop(1)
        } else {
            bodyRows += allRows
        }
    }

    val combined = headerRows + bodyRows
    val colCount = combined.maxOfOrNull { it.size } ?: 0
    if (colCount == 0) return emptyList()

    val hasHeaderRow = headerRows.isNotEmpty()
    val alignments = MutableList(colCount) { col ->
        headerRows.firstOrNull()?.getOrNull(col)?.align
            ?: bodyRows.firstOrNull()?.getOrNull(col)?.align
            ?: TableAlign.START
    }

    val headers = if (hasHeaderRow) {
        val raw = headerRows.first()
        List(colCount) { col -> raw.getOrNull(col)?.text.orEmpty() }
    } else {
        emptyList()
    }

    val extraHeaderRows = if (headerRows.size > 1) {
        headerRows.drop(1).map { row -> List(colCount) { col -> row.getOrNull(col)?.text.orEmpty() } }
    } else {
        emptyList()
    }
    val dataRows = extraHeaderRows + bodyRows.map { row ->
        List(colCount) { col -> row.getOrNull(col)?.text.orEmpty() }
    }

    if (captionText.isNotEmpty()) {
        result += MdBlock.Heading(level = 4, text = captionText)
    }
    result += MdBlock.Table(
        headers = headers,
        alignments = alignments,
        rows = dataRows,
        hasHeaderRow = hasHeaderRow
    )
    return result
}

private data class HtmlTableCell(
    val text: String,
    val align: TableAlign,
    val isHeader: Boolean
)

/**
 * Extracts `<tr>` rows at the top level of [sectionHtml], skipping nested `<table>` interiors
 * so nested tables never corrupt outer row/column counts.
 */
private fun parseHtmlTableRows(sectionHtml: String): List<List<HtmlTableCell>> {
    val rows = mutableListOf<List<HtmlTableCell>>()
    val rowRanges = findTopLevelElements(sectionHtml, setOf("tr"), skipNestedTag = "table")
    for (rowElem in rowRanges) {
        val rowAlign = parseAlignmentFromAttrs(rowElem.attrs)
        val cellElements = findTopLevelElements(rowElem.innerHtml, setOf("th", "td"), skipNestedTag = "table")
        if (cellElements.isEmpty()) continue

        val cells = mutableListOf<HtmlTableCell>()
        for ((cellTag, cellAttrs, cellContent) in cellElements) {
            val isHeader = cellTag == "th"
            val cellAlign = parseAlignmentFromAttrs(cellAttrs) ?: rowAlign ?: if (isHeader) TableAlign.START else TableAlign.START
            val colspan = REGEX_COLSPAN_ATTR.find(cellAttrs)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, MAX_COLSPAN) ?: 1
            val text = cleanHtmlTableCell(cellContent)
            cells += HtmlTableCell(text = text, align = cellAlign, isHeader = isHeader)
            repeat(colspan - 1) {
                cells += HtmlTableCell(text = "", align = cellAlign, isHeader = isHeader)
            }
        }
        if (cells.isNotEmpty()) {
            rows += cells
        }
    }
    return rows
}

private data class HtmlElementMatch(
    val tag: String,
    val attrs: String,
    val innerHtml: String
)

private fun findTopLevelElements(
    html: String,
    targetTags: Set<String>,
    skipNestedTag: String? = null
): List<HtmlElementMatch> {
    val results = mutableListOf<HtmlElementMatch>()
    val tokens = REGEX_TAG_OPEN_TOKEN.findAll(html).toList()
    var idx = 0
    var skipDepth = 0

    while (idx < tokens.size) {
        val tok = tokens[idx]
        val isClosing = tok.groupValues[1] == "/"
        val tag = tok.groupValues[2].lowercase(Locale.ROOT)
        val attrs = tok.groupValues[3]
        val isSelfClosing = attrs.trimEnd().endsWith("/")

        if (skipNestedTag != null && tag == skipNestedTag && !isSelfClosing) {
            if (isClosing) {
                if (skipDepth > 0) skipDepth--
            } else {
                skipDepth++
            }
            idx++
            continue
        }

        if (skipDepth == 0 && !isClosing && tag in targetTags) {
            val contentStart = tok.range.last + 1
            var endIdx = idx + 1
            var contentEnd = html.length
            var nestedSame = 1
            var nestedSkip = 0
            while (endIdx < tokens.size) {
                val innerTok = tokens[endIdx]
                val innerClosing = innerTok.groupValues[1] == "/"
                val innerTag = innerTok.groupValues[2].lowercase(Locale.ROOT)
                val innerSelfClosing = innerTok.groupValues[3].trimEnd().endsWith("/")

                if (skipNestedTag != null && innerTag == skipNestedTag && !innerSelfClosing) {
                    if (innerClosing) {
                        if (nestedSkip > 0) nestedSkip--
                    } else {
                        nestedSkip++
                    }
                    endIdx++
                    continue
                }
                if (nestedSkip == 0 && !innerSelfClosing) {
                    if (innerTag == tag) {
                        if (innerClosing) {
                            nestedSame--
                            if (nestedSame == 0) {
                                contentEnd = innerTok.range.first
                                endIdx++
                                break
                            }
                        } else if (tag == "tr" || tag == "td" || tag == "th") {
                            // HTML allows omitting </tr>, </td>, </th> before the next sibling.
                            contentEnd = innerTok.range.first
                            break
                        } else {
                            nestedSame++
                        }
                    } else if (nestedSame == 1 && !innerClosing &&
                        ((tag == "td" || tag == "th") && (innerTag == "td" || innerTag == "th" || innerTag == "tr"))
                    ) {
                        contentEnd = innerTok.range.first
                        break
                    } else if (nestedSame == 1 && innerClosing &&
                        ((tag == "td" || tag == "th") && innerTag == "tr")
                    ) {
                        contentEnd = innerTok.range.first
                        break
                    }
                }
                endIdx++
            }
            val innerHtml = if (contentStart <= contentEnd) html.substring(contentStart, contentEnd) else ""
            results += HtmlElementMatch(tag = tag, attrs = attrs, innerHtml = innerHtml)
            idx = endIdx
            continue
        }
        idx++
    }
    return results
}

private fun parseAlignmentFromAttrs(attrs: String): TableAlign? {
    val raw = REGEX_ALIGN_ATTR.find(attrs)?.groupValues?.get(1)
        ?: REGEX_TEXT_ALIGN_STYLE.find(attrs)?.groupValues?.get(1)
        ?: return null
    return when (raw.lowercase(Locale.ROOT)) {
        "center" -> TableAlign.CENTER
        "right", "end" -> TableAlign.END
        else -> TableAlign.START
    }
}

private fun parseHtmlDetailsBlock(htmlBlock: String, childDepth: Int): MdBlock.Details? {
    val openMatch = REGEX_OPEN_DETAILS.find(htmlBlock.trim()) ?: return null
    val openAttrs = openMatch.groupValues[1]
    val initiallyOpen = REGEX_OPEN_ATTR.containsMatchIn(openAttrs)
    val inner = extractTagInnerContent(htmlBlock, "details")
    val summaryMatch = REGEX_HTML_SUMMARY.find(inner)
    val summary = summaryMatch?.let { cleanMarkdownLine(it.groupValues[1]) }
        ?.takeIf { it.isNotBlank() }
        ?: "Details"
    val body = if (summaryMatch != null) inner.removeRange(summaryMatch.range) else inner
    val children = parseMarkdownBlocks(body.trimIndent(), depth = childDepth)
    return MdBlock.Details(summary = summary, children = children, initiallyOpen = initiallyOpen)
}

private fun parseHtmlPreBlock(htmlBlock: String): MdBlock.CodeBlock? {
    val inner = extractTagInnerContent(htmlBlock, "pre")
    val codeMatch = REGEX_HTML_CODE_WRAPPER.find(inner)
    val lang = codeMatch?.groupValues?.get(1)?.let { attrs ->
        REGEX_CODE_LANG_CLASS.find(attrs)?.groupValues?.get(1)
    }.orEmpty()
    val rawCode = codeMatch?.groupValues?.get(2) ?: inner
    val decoded = decodeHtmlEntities(rawCode).trim('\n', '\r')
    return MdBlock.CodeBlock(language = lang, code = decoded)
}

private fun parseHtmlListBlocks(htmlBlock: String, isOrdered: Boolean, indentLevel: Int = 0): List<MdBlock> {
    val tag = if (isOrdered) "ol" else "ul"
    val inner = extractTagInnerContent(htmlBlock, tag)
    val items = findTopLevelElements(inner, setOf("li"))
    val out = mutableListOf<MdBlock>()
    var orderNum = 1
    for (item in items) {
        val liContent = item.innerHtml
        // Extract nested <ul>/<ol> if present
        val nestedMatch = REGEX_NESTED_LIST_OPEN.find(liContent)
        val mainPart = if (nestedMatch != null) liContent.substring(0, nestedMatch.range.first) else liContent
        val text = cleanHtmlBlockText(mainPart)
        if (text.isNotEmpty()) {
            val marker = when {
                isOrdered -> "${orderNum++}."
                indentLevel == 0 -> "•"
                else -> "◦"
            }
            out += MdBlock.Bullet(marker = marker, text = text, indentLevel = indentLevel.coerceIn(0, 4))
        }
        if (nestedMatch != null) {
            val nestedTag = nestedMatch.groupValues[1].lowercase(Locale.ROOT)
            val nestedHtml = liContent.substring(nestedMatch.range.first)
            out += parseHtmlListBlocks(nestedHtml, isOrdered = nestedTag == "ol", indentLevel = indentLevel + 1)
        }
    }
    return out
}

private fun cleanHtmlTableCell(raw: String): String {
    var s = REGEX_HTML_COMMENT.replace(raw, "")
    s = s.replace(REGEX_BR_TAG, "\n")
    s = s.replace(REGEX_CELL_LI_OPEN, "\n• ")
    s = s.replace(REGEX_CELL_LI_CLOSE, "")
    s = s.replace(REGEX_CELL_P_BREAK, "\n")
    // Convert nested table rows cleanly if any slipped into a cell
    s = s.replace(REGEX_CELL_TR_CLOSE, "\n")
    s = s.replace(REGEX_CELL_TDH_CLOSE, " ")
    s = convertInlineHtmlToMarkdown(s, preserveAltForEmptyCell = true)
    s = decodeHtmlEntities(s)
    return s.lineSequence()
        .map { it.replace(REGEX_HORIZONTAL_WS, " ").trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
}

private fun cleanHtmlBlockText(raw: String): String {
    val withBreaks = raw.replace(REGEX_BR_TAG, "\n")
    return cleanMarkdownLine(withBreaks)
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
}

internal fun isTableStart(headerLine: String, delimiterLine: String): Boolean {
    if (!containsUnescapedPipe(headerLine) || !containsUnescapedPipe(delimiterLine)) return false
    val headerCells = splitTableRow(headerLine)
    val delimCells = splitTableRow(delimiterLine)
    if (headerCells.isEmpty() || headerCells.size != delimCells.size) return false
    return delimCells.all { cell ->
        val t = cell.trim()
        t.isNotEmpty() && REGEX_DELIM_CELL.matches(t)
    }
}

internal fun parseTableAlignments(delimiterLine: String): List<TableAlign> {
    return splitTableRow(delimiterLine).map { cell ->
        val t = cell.trim()
        val left = t.startsWith(":")
        val right = t.endsWith(":")
        when {
            left && right -> TableAlign.CENTER
            right -> TableAlign.END
            else -> TableAlign.START
        }
    }
}

internal fun splitTableRow(line: String): List<String> {
    val trimmed = line.trim()
    val start = if (trimmed.startsWith("|")) 1 else 0
    val end = if (trimmed.endsWith("|") && !isEscapedAt(trimmed, trimmed.lastIndex)) {
        trimmed.lastIndex
    } else {
        trimmed.length
    }
    if (start > end) return emptyList()

    val body = trimmed.substring(start, end)
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    var backtickRun = 0

    while (i < body.length) {
        val ch = body[i]
        if (ch == '\\' && i + 1 < body.length && body[i + 1] == '|') {
            current.append('|')
            i += 2
            continue
        }
        if (ch == '`') {
            val run = countConsecutive(body, i, '`')
            backtickRun = when {
                backtickRun == 0 -> run
                backtickRun == run -> 0
                else -> backtickRun
            }
            repeat(run) { current.append('`') }
            i += run
            continue
        }
        if (ch == '|' && backtickRun == 0) {
            cells += current.toString().trim()
            current.clear()
            i++
            continue
        }
        current.append(ch)
        i++
    }
    cells += current.toString().trim()
    return cells
}

private fun containsUnescapedPipe(line: String): Boolean {
    var i = 0
    var backtickRun = 0
    while (i < line.length) {
        val ch = line[i]
        if (ch == '\\' && i + 1 < line.length) {
            i += 2
            continue
        }
        if (ch == '`') {
            val run = countConsecutive(line, i, '`')
            backtickRun = when {
                backtickRun == 0 -> run
                backtickRun == run -> 0
                else -> backtickRun
            }
            i += run
            continue
        }
        if (ch == '|' && backtickRun == 0) return true
        i++
    }
    return false
}

private fun isEscapedAt(text: String, index: Int): Boolean {
    var slashes = 0
    var j = index - 1
    while (j >= 0 && text[j] == '\\') {
        slashes++
        j--
    }
    return slashes % 2 == 1
}

private fun countConsecutive(text: String, start: Int, ch: Char): Int {
    var end = start
    while (end < text.length && text[end] == ch) end++
    return end - start
}

private fun cleanTableCell(raw: String): String =
    cleanMarkdownLine(raw.replace(REGEX_BR_TAG, "\n"))

internal fun cleanMarkdownLine(input: String): String {
    val withoutComments = REGEX_HTML_COMMENT.replace(input, "")
    val converted = processOutsideCodeSpans(withoutComments) { chunk ->
        val withAutolinks = REGEX_AUTOLINK.replace(chunk) { match ->
            val url = match.groupValues[1]
            "[$url]($url)"
        }
        convertInlineHtmlToMarkdown(withAutolinks, preserveAltForEmptyCell = false)
    }
    return decodeHtmlEntities(converted).trim()
}

private fun convertInlineHtmlToMarkdown(chunk: String, preserveAltForEmptyCell: Boolean): String {
    if ('<' !in chunk) return chunk
    var s = chunk

    // Convert <code>/<kbd>/<tt> before stripping inner tags so examples stay intact.
    s = REGEX_INLINE_CODE.replace(s) { m ->
        val codeText = decodeHtmlEntities(m.groupValues[2].trim())
        if (codeText.isEmpty()) "" else wrapInBackticks(codeText)
    }
    // Convert <a href="...">label</a> to Markdown links (handles safe URLs only).
    s = REGEX_INLINE_ANCHOR.replace(s) { m ->
        val attrs = m.groupValues[1]
        val inner = m.groupValues[2]
        val href = extractAttr(REGEX_HREF_ATTR, attrs)?.trim().orEmpty()
        val label = REGEX_INLINE_IMG.replace(inner) { img ->
            if (preserveAltForEmptyCell) extractMeaningfulImgAlt(img.groupValues[1]) else ""
        }
        val cleanLabel = REGEX_HTML_TAG.replace(label, "").trim()
        val isSafeLink = href.startsWith("http://", ignoreCase = true) ||
            href.startsWith("https://", ignoreCase = true) ||
            href.startsWith("mailto:", ignoreCase = true)
        when {
            cleanLabel.isEmpty() -> ""
            isSafeLink -> "[$cleanLabel]($href)"
            else -> cleanLabel
        }
    }
    // Convert inline formatting tags to Markdown syntax.
    s = REGEX_INLINE_BOLD.replace(s) { m ->
        val text = m.groupValues[2].trim()
        if (text.isEmpty()) "" else "**$text**"
    }
    s = REGEX_INLINE_ITALIC.replace(s) { m ->
        val text = m.groupValues[2].trim()
        if (text.isEmpty()) "" else "*$text*"
    }
    s = REGEX_INLINE_STRIKE.replace(s) { m ->
        val text = m.groupValues[2].trim()
        if (text.isEmpty()) "" else "~~$text~~"
    }
    // Replace <img> tags: drop decorative badges, optionally keep meaningful alt in table cells.
    s = REGEX_INLINE_IMG.replace(s) { m ->
        if (preserveAltForEmptyCell) extractMeaningfulImgAlt(m.groupValues[1]) else ""
    }
    // Strip any remaining unknown HTML tags cleanly.
    return REGEX_HTML_TAG.replace(s, "")
}

private fun extractMeaningfulImgAlt(attrs: String): String {
    val src = extractAttr(REGEX_IMG_SRC_ATTR, attrs)?.lowercase(Locale.ROOT).orEmpty()
    if (BADGE_HOST_TOKENS.any { src.contains(it) }) return ""
    return extractAttr(REGEX_IMG_ALT_ATTR, attrs)?.trim().orEmpty()
}

private fun extractAttr(regex: Regex, attrs: String): String? {
    val m = regex.find(attrs) ?: return null
    return m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }
        .takeIf { it.isNotEmpty() }
}

private fun wrapInBackticks(content: String): String {
    var maxRun = 0
    var current = 0
    for (ch in content) {
        if (ch == '`') {
            current++
            if (current > maxRun) maxRun = current
        } else {
            current = 0
        }
    }
    val fence = "`".repeat(maxRun + 1)
    return if (content.startsWith('`') || content.endsWith('`')) {
        "$fence $content $fence"
    } else {
        "$fence$content$fence"
    }
}

private fun decodeHtmlEntities(input: String): String {
    if ('&' !in input) return input
    val named = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace("&mdash;", "—")
        .replace("&ndash;", "–")
        .replace("&hellip;", "…")
        .replace("&copy;", "©")
        .replace("&reg;", "®")
        .replace("&times;", "×")
        .replace("&rarr;", "→")
        .replace("&larr;", "←")
        .replace("&middot;", "·")
    return REGEX_NUMERIC_ENTITY.replace(named) { m ->
        val raw = m.groupValues[1]
        val codePoint = if (raw.startsWith("x", ignoreCase = true)) {
            raw.substring(1).toIntOrNull(16)
        } else {
            raw.toIntOrNull(10)
        }
        if (codePoint != null && Character.isValidCodePoint(codePoint)) {
            String(Character.toChars(codePoint))
        } else {
            m.value
        }
    }
}

/**
 * Strips HTML tags outside of backtick code spans so examples like `<List<String>>`
 * or `<input type="file">` remain intact.
 */
internal fun stripHtmlTagsOutsideCode(input: String): String {
    if ('<' !in input) return input
    return processOutsideCodeSpans(input) { chunk -> REGEX_HTML_TAG.replace(chunk, "") }
}

private inline fun processOutsideCodeSpans(input: String, transform: (String) -> String): String {
    if ('<' !in input) return input
    val result = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        if (input[i] == '`') {
            val run = countConsecutive(input, i, '`')
            val fence = "`".repeat(run)
            val closeIdx = input.indexOf(fence, i + run)
            if (closeIdx != -1) {
                result.append(input, i, closeIdx + run)
                i = closeIdx + run
                continue
            }
        }
        val nextTick = input.indexOf('`', i)
        val chunkEnd = if (nextTick == -1) input.length else nextTick
        val chunk = input.substring(i, chunkEnd)
        result.append(transform(chunk))
        i = chunkEnd
    }
    return result.toString()
}
