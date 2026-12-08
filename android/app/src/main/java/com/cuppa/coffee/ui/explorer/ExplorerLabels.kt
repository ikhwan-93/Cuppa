package com.cuppa.coffee.ui.explorer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.recipe.Labels

/**
 * The Explorer's own labels. The category and temperature words come from
 * `Labels`, the single place the catalog's vocabulary is defined, so a filter
 * chip and a recipe card can never show different words for the same thing.
 */
@Composable
internal fun categoryFilterLabel(filter: CategoryFilter): String = when (filter) {
    CategoryFilter.ALL -> stringResource(R.string.label_filter_all)
    CategoryFilter.ESPRESSO -> Labels.category(com.cuppa.coffee.core.model.Category.ESPRESSO)
    CategoryFilter.POUR_OVER -> Labels.category(com.cuppa.coffee.core.model.Category.POUR_OVER)
}

@Composable
internal fun temperatureFilterLabel(filter: TemperatureFilter): String = when (filter) {
    TemperatureFilter.ALL -> stringResource(R.string.label_filter_all)
    TemperatureFilter.HOT -> Labels.temperature(com.cuppa.coffee.core.model.Temperature.HOT)
    TemperatureFilter.ICED -> Labels.temperature(com.cuppa.coffee.core.model.Temperature.ICED)
}
