package com.dailybabel.android.ui.components.newspaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Root broadsheet page frame shared across all 5 tabs (`Home`, `Script`,
 * `Newspaper`, `THE RIP`, `Library`) and newspaper sub-routes.
 *
 * Exposes stable Figma MCP slots (`SlotTopBar`, `SlotHeader`, `SlotBody`,
 * `SlotFooter`). Set [scrollable] = `false` when [body] hosts its own
 * `LazyColumn` so nested scroll measurement never conflicts.
 */
@Composable
fun PaperPageFrame(
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    topBar: (@Composable () -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val containerModifier = modifier
        .fillMaxSize()
        .background(BabelTheme.colors.paperBase)
        .paperGrainOverlay()
        .testTag("PaperPageFrame")
        .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
        .padding(horizontal = BabelTheme.spacing.md, vertical = BabelTheme.spacing.md)

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.md),
    ) {
        if (topBar != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("SlotTopBar"),
            ) {
                topBar()
            }
        }
        if (header != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("SlotHeader"),
            ) {
                header()
            }
        }
        Column(
            modifier = if (scrollable) {
                Modifier
                    .fillMaxWidth()
                    .testTag("SlotBody")
            } else {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("SlotBody")
            },
            verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.md),
            content = body,
        )
        if (footer != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("SlotFooter"),
            ) {
                footer()
            }
        }
    }
}
