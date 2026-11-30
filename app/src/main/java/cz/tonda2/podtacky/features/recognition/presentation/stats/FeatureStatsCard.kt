package cz.tonda2.podtacky.features.recognition.presentation.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cz.tonda2.podtacky.R
import org.koin.androidx.compose.koinViewModel

/** Debug-only card: for how many collection photos the features are computed and how much space they take. */
@Composable
fun FeatureStatsCard(
    modifier: Modifier = Modifier,
    viewModel: FeatureStatsViewModel = koinViewModel()
) {
    val state by viewModel.screenStateStream.collectAsStateWithLifecycle()

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.features_index_title, state.totalPhotos),
                style = MaterialTheme.typography.titleMedium
            )
            state.methods.forEach { stat ->
                Text(
                    text = stringResource(
                        R.string.features_index_row,
                        stat.method.name,
                        stat.photos,
                        state.totalPhotos,
                        stat.bytes / BYTES_IN_MB
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

private const val BYTES_IN_MB = 1024.0 * 1024.0
