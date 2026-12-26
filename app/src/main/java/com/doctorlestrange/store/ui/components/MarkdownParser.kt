package com.doctorlestrange.store.ui.components

internal enum class TableAlign {
    START,
    CENTER,
    END
}

internal enum class CalloutKind(val label: String) {
    NOTE("Note"),
    TIP("Tip"),
    IMPORTANT("Important"),
    WARNING("Warning"),
    CAUTION("Caution")
}

internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Quote(val text: String, val callout: CalloutKind? = null) : MdBlock
    data class Bullet(val marker: String, val text: String, val indentLevel: Int = 0) : MdBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlign>,
        val rows: List<List<String>>
    ) : MdBlock
    data object Rule : MdBlock
}

private val REGEX_HR = Regex("^([-*_])(\\s*\\1){2,}$")
private val REGEX_SETEXT_H1 = Regex("^=+\\s*$")
private val REGEX_SETEXT_H2 = Regex("^-+\\s*$")
private val REGEX_HEADING = Regex("^(#{1,6})\\s+(.+)$")
private val REGEX_BULLET = Regex("^(\\s*)[-*+]\\s+(.+)$")
private val REGEX_NUMBERED = Regex("^(\\s*)(\\d+)\\.\\s+(.+)$")
private val REGEX_IMAGE_ONLY = Regex("^!\\[([^]]*)]\\([^)]+\\)$")
private val REGEX_LINKED_IMAGE_ONLY = Regex("^\\[!\\[([^]]*)]\\([^)]+\\)]\\([^)]+\\)$")
private val REGEX_AUTOLINK = Regex("<(https?://[^\\s>]+)>")
private val REGEX_BR_TAG = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val REGEX_HTML_TAG = Regex("</?[a-zA-Z][a-zA-Z0-9-]*(?:\\s+[^<>]*)?/?>")
private val REGEX_HTML_COMMENT = Regex("<!--.*?-->")
private val REGEX_CALLOUT = Regex("^\\[!((?:NOTE|TIP|IMPORTANT|WARNING|CAUTION))]\\s*$", RegexOption.IGNORE_CASE)
private val REGEX_DELIM_CELL = Regex("^:?-{1,}:?$")

private val SKIPPED_HTML_PREFIXES = listOf(
    "<div", "</div",
    "<p ", "<p>", "</p>",
    "<img", "<br",
    "<!--",
    "<picture", "</picture",
    "<source",
    "<align", "</align",
    "<details", "</details",
    "<summary", "</summary",
    "<center", "</center"
)

internal fun parseMarkdownBlocks(raw: String): List<MdBlock> {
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
            blocks += MdBlock.Table(headers = headers, alignments = alignments, rows = rows)
            continue
        }

        // Pure HTML layout / badge-only lines
        val lowerTrimmed = trimmed.lowercase()
        if (SKIPPED_HTML_PREFIXES.any { lowerTrimmed.startsWith(it) } ||
            (lowerTrimmed.startsWith("<a href") && lowerTrimmed.contains("<img"))
        ) {
            // Preserve inline text inside simple HTML headings like <h1 align="center">Title</h1>
            val htmlHeading = Regex("^<h([1-6])[^>]*>(.+)</h\\1>$", RegexOption.IGNORE_CASE).find(trimmed)
            if (htmlHeading != null) {
                flushParagraph()
                val level = htmlHeading.groupValues[1].toIntOrNull() ?: 2
                val text = cleanMarkdownLine(htmlHeading.groupValues[2])
                if (text.isNotEmpty()) blocks += MdBlock.Heading(level, text)
            } else {
                flushParagraph()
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

        paragraphBuffer += cleanMarkdownLine(trimmed)
        i++
    }
    flushParagraph()
    return blocks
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
    return processOutsideCodeSpans(withoutComments) { chunk ->
        val withAutolinks = REGEX_AUTOLINK.replace(chunk) { match ->
            val url = match.groupValues[1]
            "[$url]($url)"
        }
        REGEX_HTML_TAG.replace(withAutolinks, "")
    }
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .trim()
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
