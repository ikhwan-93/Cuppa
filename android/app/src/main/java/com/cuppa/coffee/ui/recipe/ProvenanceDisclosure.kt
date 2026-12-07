package com.cuppa.coffee.ui.recipe

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.ProvenanceKind
import com.cuppa.coffee.core.model.Source
import com.cuppa.coffee.core.validation.isValidSourceUrl
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.CuppaIcon
import com.cuppa.coffee.ui.components.CuppaIcons
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme

/** What happened when a source row was tapped. */
enum class SourceOpenResult { OPENED, NO_APP, INVALID }

/** What the screen should say about the last source tap. */
enum class SourceMessage { INVALID, NO_APP }

/**
 * The intent a source row would start, or null when the URL is not one the
 * validator accepts. Nothing is ever handed to the system unvalidated.
 */
fun sourceIntent(url: String): Intent? =
    if (isValidSourceUrl(url)) Intent(Intent.ACTION_VIEW, Uri.parse(url)) else null

/**
 * The production opener: it builds the validated intent, starts it, and reports
 * a device with no browser instead of letting the exception escape.
 */
@Composable
fun rememberSourceOpener(): (String) -> SourceOpenResult {
    val context = LocalContext.current
    return remember(context) {
        { url: String ->
            val intent = sourceIntent(url) ?: return@remember SourceOpenResult.INVALID
            try {
                context.startActivity(
                    if (context is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                SourceOpenResult.OPENED
            } catch (missing: ActivityNotFoundException) {
                SourceOpenResult.NO_APP
            }
        }
    }
}

/** The copy that explains why a source did not open. */
@Composable
fun SourceMessageBanner(message: SourceMessage?, modifier: Modifier = Modifier) {
    if (message == null) return

    Text(
        text = stringResource(
            when (message) {
                SourceMessage.INVALID -> R.string.recipe_source_invalid
                SourceMessage.NO_APP -> R.string.recipe_source_no_app
            },
        ),
        style = CuppaTheme.type.meta,
        color = CuppaTheme.colors.errorInk,
        modifier = modifier
            .testTag("source-message")
            .semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

/**
 * The attribution disclosure: the provenance label, the note and one row per
 * source. A row calls [onOpen] **only** when the URL passes the validator;
 * anything else calls [onInvalid] and opens nothing.
 */
@Composable
fun ProvenanceDisclosure(
    sources: List<Source>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    onInvalid: (String) -> Unit = {},
    kind: ProvenanceKind? = null,
    note: String? = null,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    var expanded by remember { mutableStateOf(true) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
    ) {
        Text(
            text = stringResource(R.string.recipe_attribution_heading),
            style = type.section,
            color = colors.ink,
        )

        CuppaCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CuppaTheme.spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(CuppaSpace.s12),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { expanded = !expanded },
                    horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = kind?.let { Labels.provenance(it) } ?: "",
                        style = type.control,
                        color = colors.secondaryInk,
                    )
                    CuppaIcon(
                        icon = if (expanded) CuppaIcons.ChevronDown else CuppaIcons.ChevronRight,
                        tint = colors.mutedInk,
                    )
                }

                if (expanded) {
                    note?.let { Text(text = it, style = type.body, color = colors.secondaryInk) }

                    sources.forEach { source ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    if (isValidSourceUrl(source.url)) {
                                        onOpen(source.url)
                                    } else {
                                        onInvalid(source.url)
                                    }
                                },
                            verticalArrangement = Arrangement.spacedBy(CuppaSpace.s4),
                        ) {
                            Text(
                                text = source.title,
                                style = type.body,
                                color = colors.accentInk,
                                textDecoration = TextDecoration.Underline,
                            )
                            Text(text = source.publisher, style = type.meta, color = colors.mutedInk)
                        }
                    }

                    Text(
                        text = stringResource(R.string.recipe_source_links_note),
                        style = type.meta,
                        color = colors.mutedInk,
                    )
                }
            }
        }
    }
}
