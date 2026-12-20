package com.movn.mcode.v1.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.core.ProvideSafeUriHandler
import com.yugahashimoto.andcode.feature.chat.MarkdownBlock
import com.yugahashimoto.andcode.feature.chat.MarkdownInline
import com.yugahashimoto.andcode.feature.chat.MarkdownLite
import com.yugahashimoto.andcode.feature.chat.boundTextForDisplay
import kotlinx.coroutines.delay

/** Renders one assistant Markdown body with v1 design-system typography and tokens. */
@Composable
internal fun V1MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MCode.colors.textPrimary,
    style: TextStyle = MCode.typography.body,
) {
    val colors = MCode.colors
    val bounded = remember(text) { boundTextForDisplay(text) }
    val blocks = remember(bounded.text) { MarkdownLite.parse(bounded.text) }
    ProvideSafeUriHandler {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val headingStyle =
                            when (block.level) {
                                1 -> MCode.typography.title2
                                2 -> MCode.typography.title3
                                3 -> MCode.typography.bodyStrong
                                else -> MCode.typography.subhead
                            }
                        V1InlineText(
                            inlines = block.inlines,
                            style = headingStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = color,
                        )
                    }
                    is MarkdownBlock.Paragraph ->
                        V1InlineText(inlines = block.inlines, style = style, color = color)
                    is MarkdownBlock.CodeBlock ->
                        V1MarkdownCodeBlock(code = block.code, language = block.language)
                    is MarkdownBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { item ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "•",
                                        style = style,
                                        color = colors.textTertiary,
                                        modifier = Modifier.width(18.dp),
                                    )
                                    Box(Modifier.weight(1f)) {
                                        V1InlineText(inlines = item, style = style, color = color)
                                    }
                                }
                            }
                        }
                    }
                    is MarkdownBlock.OrderedList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEachIndexed { index, item ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "${index + 1}.",
                                        style = style,
                                        color = colors.textTertiary,
                                        modifier = Modifier.width(26.dp),
                                    )
                                    Box(Modifier.weight(1f)) {
                                        V1InlineText(inlines = item, style = style, color = color)
                                    }
                                }
                            }
                        }
                    }
                    is MarkdownBlock.Blockquote -> {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.accent.copy(alpha = 0.55f)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                V1InlineText(
                                    inlines = block.inlines,
                                    style = style,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                    is MarkdownBlock.Table -> V1MarkdownTable(block, color, style)
                    is MarkdownBlock.DisplayMath -> {
                        Surface(
                            shape = RoundedCornerShape(MCode.radii.sm),
                            color = colors.codeSurface,
                            border = BorderStroke(1.dp, colors.cardBorder),
                        ) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = block.formula,
                                    style = MCode.typography.mono,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }
                    MarkdownBlock.HorizontalRule -> {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .height(1.dp)
                                .background(colors.divider),
                        )
                    }
                }
            }
            if (bounded.shortened) {
                Text(
                    text = "内容较长，已截断显示",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun V1InlineText(
    inlines: List<MarkdownInline>,
    style: TextStyle,
    color: Color,
) {
    val colors = MCode.colors
    val monoFamily = MCode.typography.mono.fontFamily
    val annotated =
        remember(inlines, color, colors.accent, colors.codeSurface, monoFamily) {
            buildAnnotatedString {
                fun appendInlines(nodes: List<MarkdownInline>) {
                    nodes.forEach { inline ->
                        when (inline) {
                            is MarkdownInline.Plain -> append(inline.text)
                            is MarkdownInline.Bold ->
                                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                    appendInlines(inline.inlines)
                                }
                            is MarkdownInline.Italic ->
                                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                    appendInlines(inline.inlines)
                                }
                            is MarkdownInline.Strikethrough ->
                                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                                    appendInlines(inline.inlines)
                                }
                            is MarkdownInline.Code ->
                                withStyle(
                                    SpanStyle(
                                        fontFamily = monoFamily,
                                        background = colors.codeSurface,
                                        color = color,
                                    ),
                                ) {
                                    append(inline.text)
                                }
                            is MarkdownInline.Link ->
                                withLink(
                                    LinkAnnotation.Url(
                                        inline.url,
                                        TextLinkStyles(
                                            SpanStyle(
                                                color = colors.accent,
                                                textDecoration = TextDecoration.Underline,
                                            ),
                                        ),
                                    ),
                                ) {
                                    append(inline.text)
                                }
                            is MarkdownInline.Image ->
                                withLink(
                                    LinkAnnotation.Url(
                                        inline.url,
                                        TextLinkStyles(
                                            SpanStyle(
                                                color = colors.accent,
                                                textDecoration = TextDecoration.Underline,
                                            ),
                                        ),
                                    ),
                                ) {
                                    append(inline.text.ifBlank { "[图片]" })
                                }
                        }
                    }
                }
                appendInlines(inlines)
            }
        }
    Text(
        text = annotated,
        style = style.copy(color = color, textDirection = TextDirection.Content),
    )
}

@Composable
private fun V1MarkdownCodeBlock(
    code: String,
    language: String?,
) {
    val colors = MCode.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.sm),
        color = colors.codeSurface,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = language?.takeIf { it.isNotBlank() } ?: "代码",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                clipboard.setText(AnnotatedString(code))
                                copied = true
                            }
                            .defaultMinSize(minHeight = 32.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = if (copied) colors.success else colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (copied) "已复制" else "复制",
                        style = MCode.typography.caption,
                        color = if (copied) colors.success else colors.textSecondary,
                    )
                }
            }
            SelectionContainer {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                ) {
                    Text(
                        text = code,
                        style = MCode.typography.mono,
                        color = colors.textPrimary,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun V1MarkdownTable(
    table: MarkdownBlock.Table,
    color: Color,
    style: TextStyle,
) {
    val colors = MCode.colors
    val columnCount = maxOf(table.headers.size, table.rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val tableWidth = 156.dp * columnCount
    Surface(
        shape = RoundedCornerShape(MCode.radii.sm),
        color = colors.surfaceMuted,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Column(Modifier.horizontalScroll(rememberScrollState()).width(tableWidth)) {
            Row(Modifier.fillMaxWidth().background(colors.surfaceStrong)) {
                for (column in 0 until columnCount) {
                    val cell = table.headers.getOrElse(column) { "" }
                    Box(Modifier.width(156.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        V1InlineText(
                            inlines = remember(cell) { MarkdownLite.parseInline(cell) },
                            style = style.copy(fontWeight = FontWeight.SemiBold),
                            color = color,
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
            table.rows.forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
                }
                Row(Modifier.fillMaxWidth()) {
                    for (column in 0 until columnCount) {
                        val cell = row.getOrElse(column) { "" }
                        Box(Modifier.width(156.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
                            V1InlineText(
                                inlines = remember(cell) { MarkdownLite.parseInline(cell) },
                                style = style,
                                color = color,
                            )
                        }
                    }
                }
            }
        }
    }
}
