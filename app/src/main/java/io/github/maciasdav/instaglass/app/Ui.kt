package io.github.maciasdav.instaglass.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFab
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import androidx.compose.ui.graphics.painter.Painter
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.material3.Card as M3Card
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.Slider as M3Slider
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.Text as M3Text

/*
 * Two-faced components: Miuix (HyperOS style) and Material 3. Screens are
 * written once with these and LocalUiStyle decides which one to draw.
 */

private val isMiuix: Boolean
    @Composable get() = LocalUiStyle.current == UiStyle.MIUIX

/** Shared colors, read from the active theme. */
internal object Palette {
    val primary: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val onPrimary: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary
    val onSurface: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val summary: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant
    val outline: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.outline else MaterialTheme.colorScheme.outline
    val container: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val error: Color
        @Composable get() = if (isMiuix) MiuixTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.errorContainer
}

/**
 * Screen with a large title bar that collapses on scroll. [header] stays
 * pinned between the bar and the list (the floating bar preview).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    fab: @Composable () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
    /** Subtitle under the large title (Material 3 only; Miuix doesn't use it). */
    /** Subtitle under the large title (Material 3 only; Miuix doesn't use it). */
    subtitle: String? = null,
    /**
     * App logo: instead of the large title in the bar, a header with the logo
     * left of the name and the description (home page).
     */
    brand: Painter? = null,
    content: LazyListScope.() -> Unit,
) {
    val list: LazyListScope.() -> Unit = if (brand == null) {
        content
    } else {
        {
            item(key = "brand") { BrandHeader(brand, title, subtitle) }
            content()
        }
    }
    if (isMiuix) {
        val scroll = MiuixScrollBehavior()
        MiuixScaffold(
            topBar = {
                val back: @Composable () -> Unit = {
                    if (onBack != null) {
                        MiuixIconButton(onClick = onBack, modifier = Modifier.padding(start = 12.dp)) {
                            MiuixIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MiuixTheme.colorScheme.onBackground)
                        }
                    }
                }
                if (brand != null) {
                    SmallTopAppBar(title = "", scrollBehavior = scroll, navigationIcon = back)
                } else {
                    MiuixTopAppBar(title = title, largeTitle = title, scrollBehavior = scroll, navigationIcon = back)
                }
            },
            floatingActionButton = fab,
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                header?.invoke()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .overScrollVertical()
                        .nestedScroll(scroll.nestedScrollConnection),
                    contentPadding = PaddingValues(top = 4.dp, bottom = padding.calculateBottomPadding() + 96.dp),
                    content = list,
                )
            }
        }
    } else {
        val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        M3Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            topBar = {
                val back: @Composable () -> Unit = {
                    if (onBack != null) {
                        M3IconButton(onClick = onBack) { M3Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    }
                }
                if (brand != null) {
                    androidx.compose.material3.TopAppBar(title = {}, navigationIcon = back, scrollBehavior = scroll)
                } else {
                    LargeFlexibleTopAppBar(
                        title = { M3Text(title, fontWeight = FontWeight.SemiBold) },
                        subtitle = subtitle?.let { { M3Text(it) } },
                        navigationIcon = back,
                        scrollBehavior = scroll,
                    )
                }
            },
            floatingActionButton = fab,
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                header?.invoke()
                LazyColumn(
                    modifier = Modifier.fillMaxHeight(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = padding.calculateBottomPadding() + 96.dp),
                    content = list,
                )
            }
        }
    }
}

/** Home page header: the logo left of the name and the description. */
@Composable
private fun BrandHeader(logo: Painter, title: String, subtitle: String?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (isMiuix) 24.dp else 28.dp).padding(top = 8.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(
            logo,
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)),
        )
        androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
        Column {
            if (isMiuix) {
                MiuixText(title, style = MiuixTheme.textStyles.title1, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) MiuixText(subtitle, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else {
                M3Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) {
                    M3Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A group's rows; see [group]. */
internal class GroupScope {
    val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * A titled group of rows. Miuix: all in one card. Material 3 (like the
 * Horizon launcher): each row is its own surface, 2 dp apart, with large
 * corners at the group's ends and small ones between rows.
 */
internal fun LazyListScope.group(title: String?, key: Any, build: GroupScope.() -> Unit) {
    val rows = GroupScope().apply(build).rows
    item(key = key) {
        if (isMiuix) {
            Column {
                if (title != null) SmallTitle(title)
                MiuixCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) { rows.forEach { it() } }
            }
        } else {
            Column(
                Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (title != null) {
                    M3Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
                    )
                }
                rows.forEachIndexed { i, r -> MorphingRow(i, rows.size, r) }
            }
        }
    }
}

/** The current row's press state: shared by its click and the shape-morphing surface. */
internal val LocalRowInteraction = staticCompositionLocalOf<MutableInteractionSource?> { null }

/**
 * A row in a connected group (Material 3 Expressive): when pressed its
 * corners grow into a pill with the theme's spring, and go back on release.
 */
@Composable
private fun MorphingRow(i: Int, count: Int, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val outer = 24.dp
    val inner = 6.dp
    val pill = 28.dp
    val top by animateDpAsState(if (pressed) pill else if (i == 0) outer else inner, spec, label = "top")
    val bottom by animateDpAsState(if (pressed) pill else if (i == count - 1) outer else inner, spec, label = "bottom")
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        CompositionLocalProvider(LocalRowInteraction provides source, content = content)
    }
}

/** A row's click: with the press state shared with [MorphingRow] if there is one. */
@Composable
private fun Modifier.rowClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = LocalRowInteraction.current
    return if (source != null) {
        clickable(interactionSource = source, indication = ripple(), enabled = enabled, onClick = onClick)
    } else {
        clickable(enabled = enabled, onClick = onClick)
    }
}

/** Corners of row [i] of [count] connected rows: large at the ends, small in between. */
private fun connectedShape(i: Int, count: Int, outer: Int = 20, inner: Int = 6): RoundedCornerShape {
    val top = if (i == 0) outer.dp else inner.dp
    val bottom = if (i == count - 1) outer.dp else inner.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Row icon in a rounded tonal box (Material 3). */
@Composable
private fun TonalIcon(icon: ImageVector, shape: Shape) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(42.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            M3Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/** Switch with its state drawn on the thumb (✓ / ✕), not just with color. */
@Composable
private fun IconSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean) {
    M3Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        thumbContent = {
            M3Icon(
                if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

@Composable
internal fun SwitchRow(title: String, summary: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    if (isMiuix) {
        SwitchPreference(checked = checked, onCheckedChange = onChange, title = title, summary = summary, enabled = enabled)
    } else {
        ListItem(
            headlineContent = { M3Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = summary?.let { { M3Text(it) } },
            trailingContent = { IconSwitch(checked, onChange, enabled) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.alpha(if (enabled) 1f else 0.38f).rowClick(enabled = enabled) { onChange(!checked) },
        )
    }
}

@Composable
internal fun ArrowRow(
    title: String,
    summary: String?,
    icon: ImageVector? = null,
    /** Shape of the icon container (Material 3 Expressive). */
    iconShape: Shape = RoundedCornerShape(14.dp),
    onClick: () -> Unit,
) {
    if (isMiuix) {
        ArrowPreference(
            title = title,
            summary = summary,
            startAction = icon?.let {
                {
                    MiuixIcon(
                        it, null,
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(end = 16.dp).size(24.dp),
                    )
                }
            },
            onClick = onClick,
        )
    } else {
        ListItem(
            headlineContent = { M3Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = summary?.let { { M3Text(it) } },
            leadingContent = icon?.let { { TonalIcon(it, iconShape) } },
            trailingContent = { M3Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.rowClick(onClick = onClick),
        )
    }
}

@Composable
internal fun SliderRow(
    title: String,
    summary: String?,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    canReset: Boolean,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    onReset: () -> Unit,
) {
    if (isMiuix) {
        SliderPreference(
            value = value,
            onValueChange = onChange,
            title = title,
            summary = summary,
            valueText = valueText,
            valueRange = range,
            onValueChangeFinished = onFinished,
            endActions = {
                if (canReset) {
                    MiuixText(
                        "Reset",
                        color = MiuixTheme.colorScheme.primary,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onReset)
                            .padding(horizontal = 4.dp),
                    )
                }
            },
        )
    } else {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    M3Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    if (summary != null) {
                        M3Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // The value, highlighted like in Horizon's dialogs.
                M3Text(
                    valueText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                M3Slider(
                    value = value,
                    onValueChange = onChange,
                    onValueChangeFinished = onFinished,
                    valueRange = range,
                    modifier = Modifier.weight(1f),
                )
                M3IconButton(onClick = onReset, enabled = canReset) {
                    M3Icon(Icons.Rounded.Refresh, "Reset")
                }
            }
        }
    }
}

@Composable
internal fun DropdownRow(title: String, summary: String?, items: List<String>, selected: Int, enabled: Boolean = true, onSelect: (Int) -> Unit) {
    if (isMiuix) {
        WindowDropdownPreference(
            items = items,
            selectedIndex = selected,
            title = title,
            summary = summary,
            onSelectedIndexChange = onSelect,
            enabled = enabled,
        )
    } else {
        var open by remember { mutableStateOf(false) }
        ListItem(
            headlineContent = { M3Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = { M3Text(if (summary != null) "${items[selected]} · $summary" else items[selected]) },
            trailingContent = { M3Icon(Icons.Rounded.ArrowDropDown, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.alpha(if (enabled) 1f else 0.38f).rowClick(enabled = enabled) { open = true },
        )
        if (open) {
            // Like in Horizon: a dialog with options as tonal tiles; the chosen one is filled.
            AlertDialog(
                onDismissRequest = { open = false },
                title = { M3Text(title, fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items.forEachIndexed { i, label ->
                            ChoiceTile(label, i == selected, connectedShape(i, items.size)) {
                                open = false
                                onSelect(i)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { open = false }) { M3Text("Close") } },
            )
        }
    }
}

/** An option in a single-choice list: a tonal tile; the chosen one is filled and gets a ✓. */
@Composable
private fun ChoiceTile(label: String, selected: Boolean, shape: RoundedCornerShape, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = shape,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            M3Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            if (selected) M3Icon(Icons.Rounded.Check, null)
        }
    }
}

/** Inline selector for two or more options (the preview's light/dark). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SegmentedRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (isMiuix) {
        Row(
            modifier
                .clip(RoundedCornerShape(50))
                .background(Palette.container)
                .padding(4.dp),
        ) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                MiuixText(
                    label,
                    color = if (on) Palette.onPrimary else Palette.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) Palette.primary else Color.Transparent)
                        .clickable { onSelect(i) }
                        .padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }
        }
    } else {
        SingleChoiceSegmentedButtonRow(modifier) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                ) { M3Text(label) }
            }
        }
    }
}

/** Row of color swatches: "Auto" (no color chosen) plus [Appearance.SWATCHES]. */
@Composable
internal fun ColorSwatches(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Swatch(color = null, selected = selected == 0) { onSelect(0) }
        Appearance.SWATCHES.forEach { c -> Swatch(Color(c), selected == c) { onSelect(c) } }
    }
}

@Composable
private fun Swatch(color: Color?, selected: Boolean, onClick: () -> Unit) {
    // Material 3 Expressive: the chosen one turns into a 9-sided cookie and bounces.
    val expressive = !isMiuix && selected
    val shape = if (expressive) MaterialShapes.Cookie9Sided.toShape() else CircleShape
    val scale by animateFloatAsState(
        if (selected) 1.12f else 1f,
        if (isMiuix) tween(150) else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "swatch",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(color ?: Palette.container)
            .border(if (selected) 3.dp else 1.dp, if (selected) Palette.onSurface else Palette.outline.copy(alpha = 0.4f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (color == null) {
            BodyText("A", color = Palette.onSurface)
        } else if (selected) {
            Icon(Icons.Rounded.Check, tint = Color.White)
        }
    }
}

@Composable
internal fun BodyText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (isMiuix) MiuixText(text, modifier = modifier, color = color) else M3Text(text, modifier = modifier, color = color)
}

@Composable
internal fun TitleText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (isMiuix) {
        MiuixText(text, modifier = modifier, color = color, style = MiuixTheme.textStyles.title4)
    } else {
        M3Text(text, modifier = modifier, color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun Icon(image: ImageVector, tint: Color = Palette.onSurface, modifier: Modifier = Modifier) {
    if (isMiuix) MiuixIcon(image, null, tint = tint, modifier = modifier) else M3Icon(image, null, tint = tint, modifier = modifier)
}

/** Colored card (module status). */
@Composable
internal fun ToneCard(color: Color, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(if (isMiuix) 16.dp else 24.dp)
    Column(
        Modifier
            .padding(horizontal = if (isMiuix) 12.dp else 16.dp)
            .padding(bottom = 12.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .padding(16.dp),
        content = content,
    )
}

@Composable
internal fun Fab(text: String, icon: ImageVector, onClick: () -> Unit) {
    if (isMiuix) {
        MiuixFab(onClick = onClick) { MiuixIcon(icon, text, tint = MiuixTheme.colorScheme.onPrimary) }
    } else {
        ExtendedFloatingActionButton(
            onClick = onClick,
            icon = { M3Icon(icon, null) },
            text = { M3Text(text) },
        )
    }
}

/**
 * A confirmation dialog. Miuix: HyperOS's bottom dialog. Material 3:
 * AlertDialog. [header] goes on top (an icon or a photo).
 */
@Composable
internal fun AppDialog(
    show: Boolean,
    title: String,
    message: String?,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    header: (@Composable () -> Unit)? = null,
) {
    if (isMiuix) {
        WindowDialog(show = show, title = title, summary = message, onDismissRequest = onDismiss) {
            if (header != null) {
                Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = Alignment.Center) { header() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiuixTextButton(dismissText, onClick = onDismiss, modifier = Modifier.weight(1f))
                MiuixTextButton(
                    confirmText,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    } else if (show) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = header,
            title = { M3Text(title, fontWeight = FontWeight.Bold) },
            text = message?.let { { M3Text(it) } },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = onConfirm,
                    colors = if (destructive) {
                        androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        androidx.compose.material3.ButtonDefaults.buttonColors()
                    },
                ) { M3Text(confirmText) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { M3Text(dismissText) } },
        )
    }
}
