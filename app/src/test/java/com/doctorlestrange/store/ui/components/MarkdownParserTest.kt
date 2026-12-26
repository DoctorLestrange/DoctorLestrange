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
            "Use `<List<String>>` and `<input type=\"file\">` from Docs [https://example.com](https://example.com)",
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
}
