package com.doctorlestrange.store.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesStandardGfmTableWithAlignments() {
        val md = """
            | Feature | Status | Count |
            | :--- | :---: | ---: |
            | Tables | Ready | 12 |
            | Callouts | **Beta** | 5 |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val table = blocks.single() as MdBlock.Table
        assertEquals(listOf("Feature", "Status", "Count"), table.headers)
        assertEquals(listOf(TableAlign.START, TableAlign.CENTER, TableAlign.END), table.alignments)
        assertEquals(
            listOf(
                listOf("Tables", "Ready", "12"),
                listOf("Callouts", "**Beta**", "5")
            ),
            table.rows
        )
    }

    @Test
    fun parsesTableWithoutOuterPipes() {
        val md = """
            Command | Description
            --- | ---
            build | Compile project
            test | Run unit tests
        """.trimIndent()

        val table = parseMarkdownBlocks(md).single() as MdBlock.Table
        assertEquals(listOf("Command", "Description"), table.headers)
        assertEquals(
            listOf(
                listOf("build", "Compile project"),
                listOf("test", "Run unit tests")
            ),
            table.rows
        )
    }

    @Test
    fun handlesEscapedPipesAndCodeSpanPipesInsideTableCells() {
        val md = """
            | Expression | Notes |
            | --- | --- |
            | `a \| b` | Bitwise or `x | y` |
            | A \| B | Escaped separator |
        """.trimIndent()

        val table = parseMarkdownBlocks(md).single() as MdBlock.Table
        assertEquals(2, table.rows.size)
        assertEquals("`a | b`", table.rows[0][0])
        assertEquals("Bitwise or `x | y`", table.rows[0][1])
        assertEquals("A | B", table.rows[1][0])
        assertEquals("Escaped separator", table.rows[1][1])
    }

    @Test
    fun normalizesRaggedRowsAndConvertsBrTags() {
        val md = """
            | A | B | C |
            | - | - | - |
            | 1 | Line 1<br>Line 2 |
            | x | y | z | extra |
        """.trimIndent()

        val table = parseMarkdownBlocks(md).single() as MdBlock.Table
        assertEquals(listOf("1", "Line 1\nLine 2", ""), table.rows[0])
        assertEquals(listOf("x", "y", "z"), table.rows[1])
    }

    @Test
    fun flushesPrecedingParagraphImmediatelyBeforeTable() {
        val md = """
            Overview below:
            | Key | Value |
            | --- | --- |
            | SDK | 35 |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(2, blocks.size)
        assertEquals(MdBlock.Paragraph("Overview below:"), blocks[0])
        assertTrue(blocks[1] is MdBlock.Table)
    }

    @Test
    fun keepsTableInsideFencedCodeBlockAsCode() {
        val md = """
            ```markdown
            | A | B |
            | - | - |
            | 1 | 2 |
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val code = blocks.single() as MdBlock.CodeBlock
        assertEquals("markdown", code.language)
        assertTrue(code.code.contains("| A | B |"))
    }

    @Test
    fun preservesAngleBracketsInCodeWhileConvertingAutolinks() {
        val line = "Use `<List<String>>` and `<input type=\"file\">` from <b>Docs</b> <https://example.com>"
        val cleaned = cleanMarkdownLine(line)
        assertEquals(
            "Use `<List<String>>` and `<input type=\"file\">` from **Docs** [https://example.com](https://example.com)",
            cleaned
        )
    }

    @Test
    fun parsesGitHubCalloutsAndMergesMultilineQuotes() {
        val md = """
            > [!WARNING]
            > Watch out for breaking changes.
            > Update configs first.

            > Plain quote line 1
            > Plain quote line 2
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(2, blocks.size)
        val warning = blocks[0] as MdBlock.Quote
        assertEquals(CalloutKind.WARNING, warning.callout)
        assertEquals("Watch out for breaking changes.\nUpdate configs first.", warning.text)

        val plain = blocks[1] as MdBlock.Quote
        assertNull(plain.callout)
        assertEquals("Plain quote line 1\nPlain quote line 2", plain.text)
    }

    @Test
    fun parsesNestedBulletsAndTaskLists() {
        val md = """
            - [x] Done task
              - Nested item
            - [ ] Pending task
              1. First step
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md).filterIsInstance<MdBlock.Bullet>()
        assertEquals(4, blocks.size)
        assertEquals(MdBlock.Bullet("✓", "Done task", indentLevel = 0), blocks[0])
        assertEquals(MdBlock.Bullet("◦", "Nested item", indentLevel = 1), blocks[1])
        assertEquals(MdBlock.Bullet("○", "Pending task", indentLevel = 0), blocks[2])
        assertEquals(MdBlock.Bullet("1.", "First step", indentLevel = 1), blocks[3])
    }

    @Test
    fun distinguishesSetextHeadingsFromHorizontalRules() {
        val md = """
            Main Title
            ==========

            Sub Title
            ---------

            ---
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(
            listOf(
                MdBlock.Heading(1, "Main Title"),
                MdBlock.Heading(2, "Sub Title"),
                MdBlock.Rule
            ),
            blocks
        )
    }

    @Test
    fun stripsMultilineHtmlCommentsAndPreservesAutolinksInCode() {
        val md = """
            <!--
            hidden comment line 1
            hidden comment line 2
            -->
            Visible text with `<https://example.com>` and <https://kotlinlang.org>.
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val p = blocks.single() as MdBlock.Paragraph
        assertEquals(
            "Visible text with `<https://example.com>` and [https://kotlinlang.org](https://kotlinlang.org).",
            p.text
        )
    }

    @Test
    fun parsesHtmlTableWithTheadTbodyCaptionAlignColspanAndInlineHtml() {
        val md = """
            <table>
              <caption>Comparison &amp; Status</caption>
              <thead>
                <tr>
                  <th align="left">Feature</th>
                  <th style="text-align: center">State</th>
                  <th align="right">Notes</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td><b>HTML Tables</b></td>
                  <td><code>OK</code></td>
                  <td><a href="https://example.com">Docs</a><br/>Line 2 &mdash; ready</td>
                </tr>
                <tr>
                  <td colspan="2" align="center">Merged cell</td>
                  <td>Done &#39;now&#39;</td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(2, blocks.size)
        assertEquals(MdBlock.Heading(4, "Comparison & Status"), blocks[0])
        val table = blocks[1] as MdBlock.Table
        assertTrue(table.hasHeaderRow)
        assertEquals(listOf("Feature", "State", "Notes"), table.headers)
        assertEquals(listOf(TableAlign.START, TableAlign.CENTER, TableAlign.END), table.alignments)
        assertEquals(2, table.rows.size)
        assertEquals(
            listOf("**HTML Tables**", "`OK`", "[Docs](https://example.com)\nLine 2 — ready"),
            table.rows[0]
        )
        assertEquals(listOf("Merged cell", "", "Done 'now'"), table.rows[1])
    }

    @Test
    fun parsesBodyOnlySingleLineAndUnclosedHtmlTables() {
        val bodyOnly = """
            <table>
              <tr><td>A</td><td>B</td></tr>
              <tr><td>1</td><td>2</td></tr>
            </table>
        """.trimIndent()
        val bodyTable = parseMarkdownBlocks(bodyOnly).single() as MdBlock.Table
        assertEquals(false, bodyTable.hasHeaderRow)
        assertEquals(emptyList<String>(), bodyTable.headers)
        assertEquals(listOf(listOf("A", "B"), listOf("1", "2")), bodyTable.rows)

        val singleLine = "<table><tr><th>K</th><th>V</th></tr><tr><td>x</td><td>y</td></tr></table>"
        val singleTable = parseMarkdownBlocks(singleLine).single() as MdBlock.Table
        assertTrue(singleTable.hasHeaderRow)
        assertEquals(listOf("K", "V"), singleTable.headers)
        assertEquals(listOf(listOf("x", "y")), singleTable.rows)

        val omittedClose = """
            <table>
              <tr><td>1<td>2
              <tr><td>3<td>4
            </table>
        """.trimIndent()
        val omittedTable = parseMarkdownBlocks(omittedClose).single() as MdBlock.Table
        assertEquals(listOf(listOf("1", "2"), listOf("3", "4")), omittedTable.rows)
    }

    @Test
    fun keepsNestedHtmlTableFromCorruptingOuterColumns() {
        val md = """
            <table>
              <tr><th>Outer A</th><th>Outer B</th></tr>
              <tr>
                <td><table><tr><td>Inner 1</td><td>Inner 2</td></tr></table></td>
                <td>Right</td>
              </tr>
            </table>
        """.trimIndent()
        val table = parseMarkdownBlocks(md).single() as MdBlock.Table
        assertEquals(listOf("Outer A", "Outer B"), table.headers)
        assertEquals(1, table.rows.size)
        assertEquals("Right", table.rows[0][1])
    }

    @Test
    fun parsesNestedDetailsSummaryWithInnerTable() {
        val md = """
            <details>
            <summary><b>Companion App</b></summary>

            Intro paragraph.

            <details open>
            <summary>Specs</summary>

            <table><tr><th>Key</th><th>Val</th></tr><tr><td>SDK</td><td>37</td></tr></table>

            </details>

            </details>
        """.trimIndent()

        val outer = parseMarkdownBlocks(md).single() as MdBlock.Details
        assertEquals("**Companion App**", outer.summary)
        assertEquals(false, outer.initiallyOpen)
        assertEquals(2, outer.children.size)
        assertEquals(MdBlock.Paragraph("Intro paragraph."), outer.children[0])

        val inner = outer.children[1] as MdBlock.Details
        assertEquals("Specs", inner.summary)
        assertTrue(inner.initiallyOpen)
        val innerTable = inner.children.single() as MdBlock.Table
        assertEquals(listOf("Key", "Val"), innerTable.headers)
        assertEquals(listOf(listOf("SDK", "37")), innerTable.rows)
    }

    @Test
    fun parsesHtmlPreListsHeadingsQuotesRulesAndInlineHtmlSafety() {
        val md = """
            <h2 align="center">HTML Title</h2>
            <p align="center">Visit <a href="https://example.com">Site</a> and <a href="javascript:alert(1)">Bad</a></p>
            <hr />
            <pre><code class="language-kotlin">
            val list = List&lt;String&gt;()
            </code></pre>
            <blockquote>Quote with <em>emphasis</em></blockquote>
            <ul>
              <li>First</li>
              <li>Second<ol><li>Nested 1</li></ol></li>
            </ul>
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(MdBlock.Heading(2, "HTML Title"), blocks[0])
        assertEquals(MdBlock.Paragraph("Visit [Site](https://example.com) and Bad"), blocks[1])
        assertEquals(MdBlock.Rule, blocks[2])
        assertEquals(MdBlock.CodeBlock("kotlin", "val list = List<String>()"), blocks[3])
        assertEquals(MdBlock.Quote("Quote with *emphasis*"), blocks[4])
        assertEquals(MdBlock.Bullet("•", "First", indentLevel = 0), blocks[5])
        assertEquals(MdBlock.Bullet("•", "Second", indentLevel = 0), blocks[6])
        assertEquals(MdBlock.Bullet("1.", "Nested 1", indentLevel = 1), blocks[7])
    }

    @Test
    fun preservesMeaningfulImgAltInHtmlTableCellWhileSkippingBadges() {
        val md = """
            <table>
              <tr><th>Logo</th><th>Badge</th></tr>
              <tr>
                <td><img src="https://example.com/logo.png" alt="LogoMark" /></td>
                <td><img src="https://img.shields.io/badge/CI-passing-green" alt="CI" /></td>
              </tr>
            </table>
        """.trimIndent()
        val table = parseMarkdownBlocks(md).single() as MdBlock.Table
        assertEquals(listOf("LogoMark", ""), table.rows[0])
    }
}
