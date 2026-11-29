package cz.tonda2.podtacky.features.recognition.presentation.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.core.presentation.Screen
import cz.tonda2.podtacky.features.coaster.presentation.LoadingScreen
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import org.koin.androidx.compose.koinViewModel

/** Shows the taken photo and the coasters found by it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSearchScreen(
    navController: NavController,
    viewModel: PhotoSearchViewModel = koinViewModel()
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
                title = { Text(text = stringResource(R.string.photo_search_title)) }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            AsyncImage(
                model = screenState.photoUri,
                contentDescription = stringResource(R.string.photo_search_photo_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .padding(8.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FeatureMethod.entries.forEach { method ->
                    FilterChip(
                        selected = method == screenState.config.method,
                        onClick = { viewModel.selectMethod(method) },
                        label = { Text(method.name) }
                    )
                }
            }

            val extractMs = screenState.extractMs
            val searchMs = screenState.searchMs
            if (!screenState.loading && extractMs != null && searchMs != null) {
                Text(
                    text = stringResource(R.string.photo_search_info, extractMs + searchMs),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (screenState.loading) {
                LoadingScreen(text = stringResource(R.string.photo_search_loading))
            } else if (screenState.results.isEmpty() && extractMs != null) {
                // The search finished, but no coaster reached the threshold
                Text(
                    text = stringResource(R.string.photo_search_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(screenState.results) { match ->
                        Column(
                            modifier = Modifier.clickable {
                                navController.navigate(Screen.DetailScreen.route + "/${match.coaster.coasterId}")
                            }
                        ) {
                            AsyncImage(
                                model = match.photo,
                                contentDescription = stringResource(R.string.photo_search_photo_cd),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp)
                                    .padding(8.dp)
                            )
                            Text(text = "${match.coaster.brewery} (skore ${match.score})")
                        }
                    }
                }
            }
        }
    }
}
