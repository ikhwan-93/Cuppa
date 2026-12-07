package com.cuppa.coffee.ui.recipe

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.Brewer
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.Grind
import com.cuppa.coffee.core.model.ProvenanceKind
import com.cuppa.coffee.core.model.Temperature

/**
 * The words `web/src/components/labels.ts` shows, resolved from string
 * resources so TalkBack reads the same sentence and a translation never has to
 * touch Kotlin.
 *
 * The Explorer reuses these through `ui/explorer/ExplorerLabels.kt`, so the
 * filter chips and the recipe cards cannot drift apart.
 */
object Labels {

    @Composable
    fun category(category: Category): String = when (category) {
        Category.ESPRESSO -> stringResource(R.string.label_category_espresso)
        Category.POUR_OVER -> stringResource(R.string.label_category_pour_over)
    }

    @Composable
    fun temperature(temperature: Temperature): String = when (temperature) {
        Temperature.HOT -> stringResource(R.string.label_temperature_hot)
        Temperature.ICED -> stringResource(R.string.label_temperature_iced)
    }

    @Composable
    fun brewer(brewer: Brewer): String = when (brewer) {
        Brewer.V60 -> stringResource(R.string.label_brewer_v60)
        Brewer.KALITA_WAVE -> stringResource(R.string.label_brewer_kalita_wave)
        Brewer.CHEMEX -> stringResource(R.string.label_brewer_chemex)
        Brewer.OTHER -> stringResource(R.string.label_brewer_other)
    }

    @Composable
    fun grind(grind: Grind): String = when (grind) {
        Grind.FINE -> stringResource(R.string.label_grind_fine)
        Grind.MEDIUM_FINE -> stringResource(R.string.label_grind_medium_fine)
        Grind.MEDIUM -> stringResource(R.string.label_grind_medium)
        Grind.MEDIUM_COARSE -> stringResource(R.string.label_grind_medium_coarse)
        Grind.COARSE -> stringResource(R.string.label_grind_coarse)
    }

    @Composable
    fun provenance(kind: ProvenanceKind): String = when (kind) {
        ProvenanceKind.PUBLISHED_BASELINE -> stringResource(R.string.label_provenance_published_baseline)
        ProvenanceKind.ADAPTATION -> stringResource(R.string.label_provenance_adaptation)
        ProvenanceKind.HOUSE -> stringResource(R.string.label_provenance_house)
    }
}
