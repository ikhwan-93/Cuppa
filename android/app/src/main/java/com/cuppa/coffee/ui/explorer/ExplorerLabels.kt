package com.cuppa.coffee.ui.explorer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.Temperature

/**
 * The words the web app shows in `web/src/components/labels.ts`. They come from
 * string resources so TalkBack reads the same sentence, and so a translation
 * never has to touch Kotlin.
 *
 * Task 5's `Labels` object must reuse these resources rather than repeat the
 * words in code.
 */
@Composable
internal fun categoryLabel(category: Category): String = when (category) {
    Category.ESPRESSO -> stringResource(R.string.explorer_filter_espresso)
    Category.POUR_OVER -> stringResource(R.string.explorer_filter_pour_over)
}

@Composable
internal fun temperatureLabel(temperature: Temperature): String = when (temperature) {
    Temperature.HOT -> stringResource(R.string.explorer_filter_hot)
    Temperature.ICED -> stringResource(R.string.explorer_filter_iced)
}

@Composable
internal fun categoryFilterLabel(filter: CategoryFilter): String = when (filter) {
    CategoryFilter.ALL -> stringResource(R.string.explorer_filter_all)
    CategoryFilter.ESPRESSO -> stringResource(R.string.explorer_filter_espresso)
    CategoryFilter.POUR_OVER -> stringResource(R.string.explorer_filter_pour_over)
}

@Composable
internal fun temperatureFilterLabel(filter: TemperatureFilter): String = when (filter) {
    TemperatureFilter.ALL -> stringResource(R.string.explorer_filter_all)
    TemperatureFilter.HOT -> stringResource(R.string.explorer_filter_hot)
    TemperatureFilter.ICED -> stringResource(R.string.explorer_filter_iced)
}
