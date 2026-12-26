package de.cresol.calendula

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun BoxScope.WideSettingsScrollbar(state: ScrollState) {
    CalendulaVerticalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(0.92f).padding(end = 2.dp),
    )
}

@Composable
internal fun SettingsBackArrowRow(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Back",
    title: String? = null,
    scrollState: ScrollState? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = contentDescription,
                    tint = Ink,
                )
            }
            if (title != null && scrollState != null) {
                val threshold = with(LocalDensity.current) { 64.dp.toPx() }
                val collapsed by remember(scrollState, threshold) { derivedStateOf { scrollState.value >= threshold } }
                if (collapsed) {
                    Text(
                        title,
                        Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsCollapsingTitle(
    title: String,
    scrollState: ScrollState,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val collapseRangePx = with(LocalDensity.current) { 64.dp.toPx() }
    val collapseFraction by remember(scrollState, collapseRangePx) {
        derivedStateOf {
            if (collapseRangePx <= 0f) 0f else (scrollState.value / collapseRangePx).coerceIn(0f, 1f)
        }
    }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = 1f - collapseFraction }
                .padding(top = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Normal,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedInk,
            )
        }
    }
}

@Composable
internal fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    titleSpacing: Dp = 28.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize()) {
            SettingsBackArrowRow(onBack = onBack, title = title, scrollState = scrollState)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(contentPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                        SettingsCollapsingTitle(
                            title = title,
                            scrollState = scrollState,
                        )
                        Spacer(Modifier.height(titleSpacing))
                        content()
                    }
                }
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(scrollState),
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}
