package com.doctorlestrange.store.ui.components

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doctorlestrange.store.ui.theme.JetBrainsMonoFontFamily
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.StudioMotion
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val REGEX_INLINE_IMAGE = Regex("!\\[[^]]*]\\([^)]+\\)")
private val ESCAPABLE_CHARS = setOf('\\', '|', '*', '`', '_', '[', ']', '~', '<', '>', '#')
private const val MAX_INLINE_DEPTH = 4

@Composable
fun MarkdownView(
    markdown: String,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    MarkdownBlockList(blocks = blocks, onLinkClick = onLinkClick, modifier = modifier)
}

@Composable
internal fun MarkdownView(
    blocks: List<MdBlock>,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    MarkdownBlockList(blocks = blocks, onLinkClick = onLinkClick, modifier = modifier)
}

@Composable
private fun MarkdownBlockList(
    blocks: List<MdBlock>,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val clipboard = LocalClipboard.current
    val haptics = rememberStudioHaptics()
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> MarkdownHeading(block = block, onLinkClick = onLinkClick)

                is MdBlock.Paragraph -> {
                    InlineMarkdownText(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                        onLinkClick = onLinkClick
                    )
                }

                is MdBlock.Bullet -> {
                    val markerColor = when (block.marker) {
                        "✓" -> studio.statusLive
                        "○" -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (4 + block.indentLevel * 16).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyMedium,
                            color = markerColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(22.dp)
                        )
                        InlineMarkdownText(
                            text = block.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                            onLinkClick = onLinkClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Quote -> MarkdownQuote(block = block, onLinkClick = onLinkClick)

                is MdBlock.Table -> MarkdownTable(table = block, onLinkClick = onLinkClick)

                is MdBlock.Details -> MarkdownDetails(block = block, onLinkClick = onLinkClick)

                is MdBlock.CodeBlock -> {
                    var copied by remember(block.code) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .border(1.dp, studio.hairline, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = block.language.ifBlank { "code" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    copied = true
                                    scope.launch {
                                        clipboard.setClipEntry(
                                            ClipEntry(ClipData.newPlainText("Code", block.code))
                                        )
                                        delay(1500)
                                        copied = false
                                    }
                                },
                                modifier = Modifier.testTag("markdown_code_copy")
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = if (copied) "Copied" else "Copy code",
                                    tint = if (copied) studio.statusLive else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = block.code,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }

                MdBlock.Rule -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 1.dp,
                        color = studio.hairline
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownDetails(
    block: MdBlock.Details,
    onLinkClick: (String) -> Unit
) {
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()
    var expanded by rememberSaveable(block.summary, block.initiallyOpen) {
        mutableStateOf(block.initiallyOpen)
    }
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_details")
            .clip(shape)
            .border(1.dp, studio.hairline, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .animateContentSize(animationSpec = StudioMotion.SizeSpring)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptics.tick()
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse section" else "Expand section",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            InlineMarkdownText(
                text = block.summary,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                onLinkClick = onLinkClick,
                modifier = Modifier.weight(1f)
            )
        }
        AnimatedVisibility(visible = expanded && block.children.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            ) {
                HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                Spacer(modifier = Modifier.height(10.dp))
                MarkdownBlockList(blocks = block.children, onLinkClick = onLinkClick)
            }
        }
    }
}

@Composable
private fun MarkdownHeading(
    block: MdBlock.Heading,
    onLinkClick: (String) -> Unit
) {
    val studio = LocalStudioColors.current
    val style = when (block.level) {
        1 -> MaterialTheme.typography.headlineMedium
        2 -> MaterialTheme.typography.titleLarge
        3 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.titleSmall
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (block.level <= 2) Spacer(modifier = Modifier.height(4.dp))
        InlineMarkdownText(
            text = block.text,
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            onLinkClick = onLinkClick
        )
        if (block.level <= 2) {
            HorizontalDivider(thickness = 0.75.dp, color = studio.hairline)
        }
    }
}

@Composable
private fun MarkdownQuote(
    block: MdBlock.Quote,
    onLinkClick: (String) -> Unit
) {
    val studio = LocalStudioColors.current
    val callout = block.callout
    val accentColor = when (callout) {
        CalloutKind.NOTE -> MaterialTheme.colorScheme.primary
        CalloutKind.TIP -> studio.statusLive
        CalloutKind.IMPORTANT -> MaterialTheme.colorScheme.tertiary
        CalloutKind.WARNING -> studio.statusUpdate
        CalloutKind.CAUTION -> studio.statusError
        null -> MaterialTheme.colorScheme.primary
    }
    val containerColor = if (callout != null) {
        accentColor.copy(alpha = 0.11f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
            .background(containerColor)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accentColor)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (callout != null) {
                val icon = when (callout) {
                    CalloutKind.NOTE -> Icons.Rounded.Info
                    CalloutKind.TIP -> Icons.Rounded.Lightbulb
                    CalloutKind.IMPORTANT -> Icons.Rounded.Campaign
                    CalloutKind.WARNING -> Icons.Rounded.WarningAmber
                    CalloutKind.CAUTION -> Icons.Rounded.Report
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = callout.label,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = callout.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }
            if (block.text.isNotEmpty()) {
                InlineMarkdownText(
                    text = block.text,
                    style = if (callout != null) {
                        MaterialTheme.typography.bodyMedium
                    } else {
                        MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic)
                    },
                    color = if (callout != null) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    onLinkClick = onLinkClick
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    table: MdBlock.Table,
    onLinkClick: (String) -> Unit
) {
    val allRows = remember(table) {
        if (table.hasHeaderRow && table.headers.isNotEmpty()) {
            listOf(table.headers) + table.rows
        } else {
            table.rows
        }
    }
    val colCount = remember(table, allRows) {
        maxOf(
            if (table.hasHeaderRow) table.headers.size else 0,
            allRows.maxOfOrNull { it.size } ?: 0
        )
    }
    if (colCount == 0 || allRows.isEmpty()) return

    val studio = LocalStudioColors.current
    val shape = RoundedCornerShape(12.dp)
    val totalRows = allRows.size
    val hDivCount = (totalRows - 1).coerceAtLeast(0)
    val vDivCount = (colCount - 1).coerceAtLeast(0)

    val headerBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    val zebraBg = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
    val headerTextColor = MaterialTheme.colorScheme.onSurface
    val bodyTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
    val headerStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val bodyStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = 13.sp,
        lineHeight = 19.sp
    )
    val dividerColor = studio.hairline
    val colDividerColor = studio.hairline.copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_table")
            .clip(shape)
            .border(1.dp, dividerColor, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .horizontalScroll(rememberScrollState())
    ) {
        Layout(
            content = {
                // 1) Row backgrounds
                for (r in 0 until totalRows) {
                    val isHeader = table.hasHeaderRow && r == 0
                    val isZebra = if (table.hasHeaderRow) (r > 0 && r % 2 == 0) else (r % 2 == 1)
                    val bg = when {
                        isHeader -> headerBg
                        isZebra -> zebraBg
                        else -> Color.Transparent
                    }
                    Box(modifier = Modifier.background(bg))
                }
                // 2) Cells (row-major)
                for (r in 0 until totalRows) {
                    val isHeader = table.hasHeaderRow && r == 0
                    val row = allRows[r]
                    for (c in 0 until colCount) {
                        val align = table.alignments.getOrElse(c) { TableAlign.START }
                        val boxAlign = when (align) {
                            TableAlign.START -> Alignment.CenterStart
                            TableAlign.CENTER -> Alignment.Center
                            TableAlign.END -> Alignment.CenterEnd
                        }
                        val textAlign = when (align) {
                            TableAlign.START -> TextAlign.Start
                            TableAlign.CENTER -> TextAlign.Center
                            TableAlign.END -> TextAlign.End
                        }
                        Box(
                            contentAlignment = boxAlign,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            InlineMarkdownText(
                                text = row.getOrElse(c) { "" },
                                style = (if (isHeader) headerStyle else bodyStyle).copy(textAlign = textAlign),
                                color = if (isHeader) headerTextColor else bodyTextColor,
                                onLinkClick = onLinkClick
                            )
                        }
                    }
                }
                // 3) Horizontal dividers between rows
                for (r in 0 until hDivCount) {
                    val isHeaderDiv = table.hasHeaderRow && r == 0
                    Box(modifier = Modifier.background(if (isHeaderDiv) dividerColor else colDividerColor))
                }
                // 4) Vertical dividers between columns
                repeat(vDivCount) {
                    Box(modifier = Modifier.background(colDividerColor))
                }
            }
        ) { measurables, _ ->
            var offset = 0
            val bgMeas = measurables.subList(offset, offset + totalRows)
            offset += totalRows
            val cellMeas = measurables.subList(offset, offset + totalRows * colCount)
            offset += totalRows * colCount
            val hDivMeas = measurables.subList(offset, offset + hDivCount)
            offset += hDivCount
            val vDivMeas = measurables.subList(offset, offset + vDivCount)

            val minColPx = 68.dp.roundToPx()
            val maxColPx = 260.dp.roundToPx()
            val minRowPx = 36.dp.roundToPx()
            val headerDividerPx = 1.dp.roundToPx().coerceAtLeast(1)
            val thinDividerPx = 1.dp.roundToPx().coerceAtLeast(1)

            val colWidths = IntArray(colCount) { c ->
                var maxW = 0
                for (r in 0 until totalRows) {
                    val w = cellMeas[r * colCount + c].maxIntrinsicWidth(Constraints.Infinity)
                    if (w > maxW) maxW = w
                }
                maxW.coerceIn(minColPx, maxColPx)
            }

            val cellPlaceables = Array(totalRows * colCount) { idx ->
                val col = idx % colCount
                val w = colWidths[col]
                cellMeas[idx].measure(Constraints(minWidth = w, maxWidth = w))
            }

            val rowHeights = IntArray(totalRows) { r ->
                var maxH = minRowPx
                for (c in 0 until colCount) {
                    val h = cellPlaceables[r * colCount + c].height
                    if (h > maxH) maxH = h
                }
                maxH
            }

            val totalWidth = colWidths.sum()
            val totalHeight = rowHeights.sum()

            val bgPlaceables = bgMeas.mapIndexed { r, m ->
                m.measure(Constraints.fixed(totalWidth, rowHeights[r]))
            }
            val hDivPlaceables = hDivMeas.mapIndexed { r, m ->
                val divH = if (table.hasHeaderRow && r == 0) headerDividerPx else thinDividerPx
                m.measure(Constraints.fixed(totalWidth, divH))
            }
            val vDivPlaceables = vDivMeas.map { m ->
                m.measure(Constraints.fixed(thinDividerPx, totalHeight))
            }

            layout(totalWidth, totalHeight) {
                var y = 0
                for (r in 0 until totalRows) {
                    bgPlaceables[r].placeRelative(0, y)
                    var x = 0
                    for (c in 0 until colCount) {
                        val p = cellPlaceables[r * colCount + c]
                        val cellY = y + (rowHeights[r] - p.height) / 2
                        p.placeRelative(x, cellY)
                        x += colWidths[c]
                    }
                    y += rowHeights[r]
                    if (r < hDivCount) {
                        val divH = if (table.hasHeaderRow && r == 0) headerDividerPx else thinDividerPx
                        hDivPlaceables[r].placeRelative(0, y - divH)
                    }
                }
                var vx = 0
                for (c in 0 until vDivCount) {
                    vx += colWidths[c]
                    vDivPlaceables[c].placeRelative(vx, 0)
                }
            }
        }
    }
}

@Composable
private fun InlineMarkdownText(
    text: String,
    style: TextStyle,
    color: Color,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    // Keep callback reference stable inside a State so AnnotatedString is never rebuilt on lambda identity changes.
    val linkClickState = rememberUpdatedState(onLinkClick)
    val annotated = remember(text, primary, codeBg) {
        buildInlineMarkdown(text, primary, codeBg, linkClickState)
    }
    Text(
        text = annotated,
        style = style.copy(color = color),
        modifier = modifier
    )
}

private fun buildInlineMarkdown(
    input: String,
    linkColor: Color,
    codeBg: Color,
    linkClickState: State<(String) -> Unit>
): AnnotatedString {
    val cleaned = input.replace(REGEX_INLINE_IMAGE, "").trim()
    return buildAnnotatedString {
        appendInlineMarkdown(cleaned, linkColor, codeBg, linkClickState, depth = 0)
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBg: Color,
    linkClickState: State<(String) -> Unit>,
    depth: Int
) {
    if (depth > MAX_INLINE_DEPTH) {
        append(text)
        return
    }
    var idx = 0
    val len = text.length
    while (idx < len) {
        val ch = text[idx]

        // Backslash escape
        if (ch == '\\' && idx + 1 < len && text[idx + 1] in ESCAPABLE_CHARS) {
            append(text[idx + 1])
            idx += 2
            continue
        }

        // Inline code span (supports multi-backtick runs like ``foo `bar` ``)
        if (ch == '`') {
            var run = 0
            while (idx + run < len && text[idx + run] == '`') run++
            val fence = "`".repeat(run)
            val end = text.indexOf(fence, idx + run)
            if (end != -1) {
                var code = text.substring(idx + run, end)
                if (code.length >= 2 && code.startsWith(' ') && code.endsWith(' ') && code.any { it != ' ' }) {
                    code = code.substring(1, code.lastIndex)
                }
                val start = length
                append(" $code ")
                addStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        background = codeBg,
                        fontSize = 12.sp
                    ),
                    start,
                    length
                )
                idx = end + run
                continue
            }
            append(fence)
            idx += run
            continue
        }

        // Link [label](url) with nested inline formatting inside label
        if (ch == '[') {
            val closeBracket = findMatchingBracket(text, idx)
            if (closeBracket != -1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                val closeParen = findClosingParen(text, closeBracket + 2)
                if (closeParen != -1) {
                    val label = text.substring(idx + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen).trim()
                    val isSupportedLink = url.startsWith("http://", ignoreCase = true) ||
                        url.startsWith("https://", ignoreCase = true) ||
                        url.startsWith("mailto:", ignoreCase = true)
                    val start = length
                    if (isSupportedLink) {
                        val linkStyles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                        val linkAnnotation = LinkAnnotation.Url(
                            url = url,
                            styles = linkStyles,
                            linkInteractionListener = { linkClickState.value(url) }
                        )
                        pushLink(linkAnnotation)
                        appendInlineMarkdown(label, linkColor, codeBg, linkClickState, depth + 1)
                        pop()
                    } else {
                        appendInlineMarkdown(label, linkColor, codeBg, linkClickState, depth + 1)
                        if (length > start) {
                            addStyle(
                                SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                                start,
                                length
                            )
                        }
                    }
                    idx = closeParen + 1
                    continue
                }
            }
            append(ch)
            idx++
            continue
        }

        // Bold + Italic ***text*** or ___text___
        if ((text.startsWith("***", idx) || (text.startsWith("___", idx) && isOpenWordBoundary(text, idx)))) {
            val delim = text.substring(idx, idx + 3)
            val requireWord = delim[0] == '_'
            val end = findClosingDelimiter(text, idx + 3, delim, requireWord)
            if (end != -1) {
                val start = length
                appendInlineMarkdown(text.substring(idx + 3, end), linkColor, codeBg, linkClickState, depth + 1)
                addStyle(
                    SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                    start,
                    length
                )
                idx = end + 3
                continue
            }
        }

        // Bold **text** or __text__
        if (text.startsWith("**", idx) || (text.startsWith("__", idx) && isOpenWordBoundary(text, idx))) {
            val delim = text.substring(idx, idx + 2)
            val requireWord = delim[0] == '_'
            val end = findClosingDelimiter(text, idx + 2, delim, requireWord)
            if (end != -1) {
                val start = length
                appendInlineMarkdown(text.substring(idx + 2, end), linkColor, codeBg, linkClickState, depth + 1)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                idx = end + 2
                continue
            }
        }

        // Strikethrough ~~text~~
        if (text.startsWith("~~", idx)) {
            val end = findClosingDelimiter(text, idx + 2, "~~", requireWordBoundary = false)
            if (end != -1) {
                val start = length
                appendInlineMarkdown(text.substring(idx + 2, end), linkColor, codeBg, linkClickState, depth + 1)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
                idx = end + 2
                continue
            }
        }

        // Italic *text* or _text_ (word-boundary guarded so snake_case_name stays plain)
        if (ch == '*' || (ch == '_' && isOpenWordBoundary(text, idx))) {
            val delim = ch.toString()
            val end = findClosingDelimiter(text, idx + 1, delim, requireWordBoundary = ch == '_')
            if (end != -1) {
                val start = length
                appendInlineMarkdown(text.substring(idx + 1, end), linkColor, codeBg, linkClickState, depth + 1)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                idx = end + 1
                continue
            }
        }

        append(ch)
        idx++
    }
}

private fun isOpenWordBoundary(text: String, index: Int): Boolean =
    index == 0 || !text[index - 1].isLetterOrDigit()

private fun isCloseWordBoundary(text: String, endExclusive: Int): Boolean =
    endExclusive >= text.length || !text[endExclusive].isLetterOrDigit()

private fun findClosingDelimiter(
    text: String,
    contentStart: Int,
    delim: String,
    requireWordBoundary: Boolean
): Int {
    if (contentStart >= text.length || text[contentStart].isWhitespace()) return -1
    var search = contentStart
    while (search < text.length) {
        val candidate = text.indexOf(delim, search)
        if (candidate == -1) return -1
        if (candidate > contentStart &&
            text[candidate - 1] != '\\' &&
            !text[candidate - 1].isWhitespace() &&
            (!requireWordBoundary || isCloseWordBoundary(text, candidate + delim.length))
        ) {
            return candidate
        }
        search = candidate + 1
    }
    return -1
}

private fun findMatchingBracket(text: String, openIdx: Int): Int {
    var depth = 0
    var i = openIdx
    while (i < text.length) {
        when (text[i]) {
            '\\' -> i++
            '[' -> depth++
            ']' -> {
                depth--
                if (depth == 0) return i
            }
        }
        i++
    }
    return -1
}

private fun findClosingParen(text: String, startIdx: Int): Int {
    var depth = 1
    var i = startIdx
    while (i < text.length) {
        when (text[i]) {
            '\\' -> i++
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0) return i
            }
        }
        i++
    }
    return -1
}
