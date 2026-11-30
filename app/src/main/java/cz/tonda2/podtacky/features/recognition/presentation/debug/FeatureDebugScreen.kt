package cz.tonda2.podtacky.features.recognition.presentation.debug

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import org.koin.androidx.compose.koinViewModel

/** Debug-only screen showing detected keypoints of a coaster photo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureDebugScreen(
    navController: NavController,
    viewModel: FeatureDebugViewModel = koinViewModel()
) {
    val screenState by viewModel.screenStateStream.collectAsStateWithLifecycle()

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
                title = { Text(text = stringResource(R.string.features_debug_title, screenState.title)) }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FeatureMethod.entries.forEach { method ->
                    FilterChip(
                        selected = method == screenState.method,
                        onClick = { viewModel.selectMethod(method) },
                        label = { Text(method.name) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoSide.entries.forEach { side ->
                    FilterChip(
                        selected = side == screenState.side,
                        onClick = { viewModel.selectSide(side) },
                        label = { Text(stringResource(side.label)) }
                    )
                }
            }

            when {
                screenState.noPhoto -> Text(stringResource(R.string.features_no_photo))
                screenState.loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                screenState.error != null -> Text(
                    text = screenState.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
                screenState.notComputed -> Text(stringResource(R.string.features_not_computed))
                else -> screenState.analysis?.let { FeatureAnalysisView(it) }
            }
        }
    }
}

@Composable
private fun FeatureAnalysisView(analysis: FeatureAnalysis) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(
            bitmap = analysis.image.asImageBitmap(),
            contentDescription = stringResource(R.string.features_image_cd),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth()
        )
        Text(stringResource(R.string.features_keypoints, analysis.keypointCount, analysis.image.width, analysis.image.height))
    }
}
