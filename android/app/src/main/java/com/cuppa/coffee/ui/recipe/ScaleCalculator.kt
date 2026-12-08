package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.ui.components.CuppaButton
import com.cuppa.coffee.ui.components.CuppaButtonVariant
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.CuppaIcon
import com.cuppa.coffee.ui.components.CuppaIcons
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * The dose calculator.
 *
 * The field accepts partial input and the parser decides: an invalid draft
 * leaves the figures where they were and marks the preview stale, and the error
 * only appears once the field has been left. The decimal keyboard is a hint
 * only — the parser is the authority.
 */
@Composable
fun ScaleCalculator(
    category: Category,
    dose: DoseState,
    baseTenths: Int,
    errorVisible: Boolean,
    onDraft: (String) -> Unit,
    onStep: (Int) -> Unit,
    onReset: () -> Unit,
    onBlur: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val range = doseRangeCopy(category)

    val error = if (dose.stale && errorVisible) {
        when (dose.draftResult) {
            DoseDraft.Range -> stringResource(R.string.recipe_dose_error_range, range)
            else -> stringResource(R.string.recipe_dose_error_format, range)
        }
    } else {
        null
    }

    CuppaCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CuppaTheme.spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
        ) {
            Text(
                text = stringResource(R.string.recipe_scale_heading),
                style = type.section,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.recipe_scale_range, range),
                style = type.meta,
                color = colors.mutedInk,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s12),
                verticalAlignment = Alignment.Bottom,
            ) {
                DoseField(
                    draft = dose.draft,
                    error = error,
                    stale = dose.stale,
                    onDraft = onDraft,
                    onBlur = onBlur,
                    modifier = Modifier.weight(1f),
                )
                DoseStepButton(
                    icon = CuppaIcons.Minus,
                    description = stringResource(R.string.recipe_dose_decrease),
                    onClick = { onStep(-1) },
                    modifier = Modifier.testTag("dose-decrease"),
                )
                DoseStepButton(
                    icon = CuppaIcons.Plus,
                    description = stringResource(R.string.recipe_dose_increase),
                    onClick = { onStep(1) },
                    modifier = Modifier.testTag("dose-increase"),
                )
            }

            CuppaButton(
                text = stringResource(R.string.recipe_dose_reset),
                onClick = onReset,
                variant = CuppaButtonVariant.NEUTRAL,
                enabled = canResetDose(dose, baseTenths),
                icon = CuppaIcons.RotateCcw,
                modifier = Modifier.testTag("dose-reset"),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
                verticalAlignment = Alignment.Top,
            ) {
                CuppaIcon(icon = CuppaIcons.Alert, tint = colors.mutedInk)
                Text(
                    text = stringResource(R.string.recipe_capacity_warning),
                    style = type.body,
                    color = colors.secondaryInk,
                )
            }

            if (dose.stale) {
                Text(
                    text = stringResource(R.string.recipe_dose_stale),
                    style = type.meta,
                    color = colors.mutedInk,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

@Composable
private fun DoseField(
    draft: String,
    error: String?,
    stale: Boolean,
    onDraft: (String) -> Unit,
    onBlur: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    var hadFocus by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = draft,
        onValueChange = onDraft,
        singleLine = true,
        isError = error != null,
        shape = CuppaShape.control,
        textStyle = type.body.copy(color = colors.ink),
        label = {
            Text(
                text = stringResource(R.string.recipe_dose_label),
                style = type.meta,
                color = colors.mutedInk,
            )
        },
        supportingText = when {
            error != null -> {
                { Text(text = error, style = type.meta, color = colors.errorInk) }
            }

            stale -> {
                {
                    Text(
                        text = stringResource(R.string.recipe_dose_hint_stale),
                        style = type.meta,
                        color = colors.mutedInk,
                    )
                }
            }

            else -> null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            focusedBorderColor = colors.accentInk,
            unfocusedBorderColor = colors.controlLine,
            errorBorderColor = colors.errorInk,
            cursorColor = colors.accentInk,
            focusedLabelColor = colors.accentInk,
            unfocusedLabelColor = colors.mutedInk,
        ),
        modifier = modifier
            .testTag("dose-field")
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    hadFocus = true
                } else if (hadFocus) {
                    onBlur()
                }
            },
    )
}

/**
 * An icon-only stepper control: doc 01's 48 × 48 minimum, the 8-unit control
 * radius and the control line, with the label carried by the control itself.
 */
@Composable
private fun DoseStepButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = CuppaTarget.min, minHeight = CuppaTarget.min)
            .clip(CuppaShape.control)
            .background(colors.surface)
            .border(1.dp, colors.controlLine, CuppaShape.control)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CuppaIcon(icon = icon, tint = colors.ink)
    }
}
