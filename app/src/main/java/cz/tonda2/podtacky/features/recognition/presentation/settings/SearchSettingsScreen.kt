package cz.tonda2.podtacky.features.recognition.presentation.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.core.presentation.Screen
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.presentation.stats.FeatureStatsCard
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

/** Debug-only screen: parameters of the search by photo, computed features and the benchmark. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSettingsScreen(
    navController: NavController,
    viewModel: SearchSettingsViewModel = koinViewModel()
) {
    val config by viewModel.config.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.back_button)
                        )
                    }
                },
                title = { Text(text = stringResource(R.string.search_settings_title)) }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = stringResource(R.string.search_settings_parameters), style = MaterialTheme.typography.titleMedium)

                    Text(text = stringResource(R.string.search_settings_method), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FeatureMethod.entries.forEach { method ->
                            FilterChip(
                                selected = method == config.method,
                                onClick = { viewModel.selectMethod(method) },
                                label = { Text(method.name) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.search_settings_ratio, String.format(Locale.US, "%.2f", config.ratio)),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = config.ratio,
                        onValueChange = viewModel::setRatio,
                        valueRange = SearchSettingsViewModel.MIN_RATIO..SearchSettingsViewModel.MAX_RATIO,
                        steps = SearchSettingsViewModel.RATIO_STEPS
                    )
                    Text(text = stringResource(R.string.search_settings_ratio_hint), style = MaterialTheme.typography.bodySmall)

                    Text(text = stringResource(R.string.search_settings_k, config.k), style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = config.k.toFloat(),
                        onValueChange = viewModel::setK,
                        valueRange = SearchSettingsViewModel.MIN_K.toFloat()..SearchSettingsViewModel.MAX_K.toFloat(),
                        steps = SearchSettingsViewModel.MAX_K - SearchSettingsViewModel.MIN_K - 1
                    )

                    Text(
                        text = stringResource(R.string.search_settings_threshold, config.threshold),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = config.threshold.toFloat(),
                        onValueChange = viewModel::setThreshold,
                        valueRange = SearchSettingsViewModel.MIN_THRESHOLD.toFloat()..SearchSettingsViewModel.MAX_THRESHOLD.toFloat(),
                        steps = SearchSettingsViewModel.MAX_THRESHOLD - SearchSettingsViewModel.MIN_THRESHOLD - 1
                    )
                    Text(text = stringResource(R.string.search_settings_threshold_hint), style = MaterialTheme.typography.bodySmall)

                    TextButton(onClick = viewModel::reset, modifier = Modifier.align(Alignment.End)) {
                        Text(text = stringResource(R.string.search_settings_reset))
                    }
                }
            }

            FeatureStatsCard()

            OutlinedButton(
                onClick = { navController.navigate(Screen.BenchmarkScreen.route) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.benchmark_title))
            }
        }
    }
}
