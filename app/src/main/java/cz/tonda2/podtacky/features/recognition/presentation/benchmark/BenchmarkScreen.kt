package cz.tonda2.podtacky.features.recognition.presentation.benchmark

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.data.BenchmarkProgress
import cz.tonda2.podtacky.features.recognition.domain.BenchmarkPhoto
import cz.tonda2.podtacky.features.recognition.domain.ConfigSummary
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.QueryCondition
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

/**
 * Debug-only screen: test photos with the coasters on them, and a run of all of them
 * against the collection with Hit@K, MRR and times.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun BenchmarkScreen(
    navController: NavController,
    viewModel: BenchmarkViewModel = koinViewModel()
) {
    val state by viewModel.screenStateStream.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The collection may have changed meanwhile
    LaunchedEffect(Unit) { viewModel.refresh() }

    // The phone mustn't fall asleep in the middle of a run that takes minutes
    val view = LocalView.current
    DisposableEffect(state.run.running) {
        view.keepScreenOn = state.run.running
        onDispose { view.keepScreenOn = false }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) viewModel.addCaptured()
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) viewModel.add(uris)
    }
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA) { granted ->
        if (granted) takePicture.launch(viewModel.captureUri())
    }

    state.photos.assigning?.let { row ->
        BenchmarkAssignDialog(
            row = row,
            coasters = state.photos.coasters,
            condition = state.photos.condition,
            onConditionSelect = viewModel::selectCondition,
            onCoasterSelect = { viewModel.assignCoaster(row, it) },
            onNegativeSelect = { viewModel.assignNegative(row) },
            onDismiss = viewModel::closeAssign
        )
    }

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
                title = { Text(text = stringResource(R.string.benchmark_title)) }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DatasetCard(
                    photos = state.photos,
                    onTakePhoto = {
                        if (cameraPermission.status.isGranted) {
                            takePicture.launch(viewModel.captureUri())
                        } else {
                            cameraPermission.launchPermissionRequest()
                        }
                    },
                    onPickPhotos = {
                        pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
            }

            item {
                Text(text = stringResource(R.string.benchmark_methods), style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeatureMethod.entries.forEach { method ->
                        FilterChip(
                            selected = method in state.config.methods,
                            enabled = !state.run.running,
                            onClick = { viewModel.toggleMethod(method) },
                            label = { Text(method.name) }
                        )
                    }
                }
            }

            item {
                Text(text = stringResource(R.string.benchmark_keypoints), style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BenchmarkViewModel.KEYPOINT_COUNTS.forEach { count ->
                        FilterChip(
                            selected = count in state.config.keypointCounts,
                            enabled = !state.run.running,
                            onClick = { viewModel.toggleKeypoints(count) },
                            label = { Text(count.toString()) }
                        )
                    }
                }
            }

            item {
                Text(text = stringResource(R.string.benchmark_ratios), style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BenchmarkViewModel.RATIOS.forEach { ratio ->
                        FilterChip(
                            selected = ratio in state.config.ratios,
                            enabled = !state.run.running,
                            onClick = { viewModel.toggleRatio(ratio) },
                            label = { Text(ratio.toString()) }
                        )
                    }
                }
            }

            item {
                if (state.run.running) {
                    OutlinedButton(onClick = { viewModel.cancel() }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.benchmark_cancel))
                    }
                } else {
                    Button(
                        onClick = { viewModel.start() },
                        enabled = state.photos.queryCount > 0 &&
                            state.config.methods.isNotEmpty() &&
                            state.config.keypointCounts.isNotEmpty() &&
                            state.config.ratios.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(R.string.benchmark_start))
                    }
                }
            }

            state.run.progress?.let { progress ->
                item { ProgressCard(progress) }
            }

            state.run.error?.let { error ->
                item { Text(text = error, color = MaterialTheme.colorScheme.error) }
            }

            if (state.run.cancelled) {
                item { Text(text = stringResource(R.string.benchmark_cancelled)) }
            }

            if (state.run.warnings.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.benchmark_warnings, state.run.warnings.joinToString()),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (state.run.skipped.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.benchmark_skipped, state.run.skipped.joinToString()),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (state.run.resultFiles.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = stringResource(R.string.benchmark_results), style = MaterialTheme.typography.titleSmall)
                        state.run.resultFiles.forEach { file ->
                            Text(text = file.absolutePath, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = {
                            val uris = ArrayList(state.run.resultFiles.map { viewModel.shareUri(it) })
                            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "text/csv"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, null))
                        }) {
                            Text(text = stringResource(R.string.benchmark_share))
                        }
                    }
                }
            }

            if (state.run.summaries.isNotEmpty()) {
                item { SummaryRow(SummaryCells.header(), bold = true) }
                items(state.run.summaries) { summary ->
                    SummaryRow(SummaryCells.of(summary))
                    HorizontalDivider()
                }
            }

            if (state.photos.rows.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.benchmark_photos_title, state.photos.rows.size),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(state.photos.rows.asReversed(), key = { it.photo.fileName }) { row ->
                    PhotoRow(
                        row = row,
                        onClick = { viewModel.openAssign(row) },
                        onDelete = { viewModel.delete(row) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DatasetCard(
    photos: BenchmarkPhotos,
    onTakePhoto: () -> Unit,
    onPickPhotos: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = stringResource(R.string.benchmark_dataset), style = MaterialTheme.typography.titleMedium)
            Text(text = stringResource(R.string.benchmark_dataset_queries, photos.queryCount, photos.coasterCount))
            Text(text = stringResource(R.string.benchmark_dataset_negatives, photos.negativeCount))
            if (photos.unassignedCount > 0) {
                Text(
                    text = stringResource(R.string.benchmark_dataset_unassigned, photos.unassignedCount),
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (photos.missingCount > 0) {
                Text(
                    text = stringResource(R.string.benchmark_dataset_missing, photos.missingCount),
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(text = stringResource(R.string.benchmark_dataset_hint), style = MaterialTheme.typography.bodySmall)
            Text(text = photos.path, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTakePhoto, enabled = !photos.saving) {
                    Text(text = stringResource(R.string.benchmark_take_photo))
                }
                OutlinedButton(onClick = onPickPhotos, enabled = !photos.saving) {
                    Text(text = stringResource(R.string.benchmark_pick_photos))
                }
            }
            if (photos.saving) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** Test photo → the coaster on it. */
@Composable
private fun PhotoRow(
    row: BenchmarkPhotoRow,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AsyncImage(
            model = row.file,
            contentDescription = stringResource(R.string.benchmark_photo_cd),
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp)
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        if (row.coaster != null) {
            AsyncImage(
                model = coasterPhoto(row.coaster),
                contentDescription = row.coaster.brewery,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            when {
                row.coaster != null -> Text(text = row.coaster.brewery, style = MaterialTheme.typography.bodyMedium)
                row.photo.isNegative -> Text(text = stringResource(R.string.benchmark_photo_negative))
                row.photo.kind == BenchmarkPhoto.Kind.UNASSIGNED -> Text(
                    text = stringResource(R.string.benchmark_photo_unassigned),
                    color = MaterialTheme.colorScheme.error
                )
                else -> Text(text = stringResource(R.string.benchmark_photo_missing), color = MaterialTheme.colorScheme.error)
            }
            row.photo.condition?.takeIf { it != QueryCondition.OTHER }?.let { condition ->
                Text(text = conditionLabel(condition), style = MaterialTheme.typography.bodySmall)
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.benchmark_photo_delete))
        }
    }
}

@Composable
private fun ProgressCard(progress: BenchmarkProgress) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (progress.loadingCollection) {
                    stringResource(
                        R.string.benchmark_progress_loading,
                        progress.method.name,
                        progress.maxKeypoints,
                        progress.step,
                        progress.stepCount
                    )
                } else {
                    stringResource(
                        R.string.benchmark_progress_photos,
                        progress.method.name,
                        progress.maxKeypoints,
                        progress.step,
                        progress.stepCount,
                        progress.photosDone,
                        progress.photoCount
                    )
                },
                style = MaterialTheme.typography.titleSmall
            )
            LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(
                    R.string.benchmark_progress_time,
                    formatDuration(progress.elapsedMs),
                    progress.remainingMs?.let { "~" + formatDuration(it) } ?: "…"
                ),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** Columns of the summary table. */
private object SummaryCells {
    val weights = listOf(1.2f, 0.9f, 0.7f, 1f, 1f, 1f, 0.8f, 1.1f)

    @Composable
    fun header() = listOf(
        stringResource(R.string.benchmark_column_method),
        stringResource(R.string.benchmark_column_keypoints),
        "c",
        "Hit@1",
        "Hit@10",
        "MRR",
        stringResource(R.string.benchmark_column_negative),
        stringResource(R.string.benchmark_column_time)
    )

    fun of(summary: ConfigSummary) = listOf(
        summary.method.name,
        summary.maxKeypoints.toString(),
        summary.ratio.toString(),
        percent(summary.hitAt1),
        percent(summary.hitAt10),
        String.format(Locale.US, "%.2f", summary.mrr),
        summary.medianNegativeTopScore?.let { String.format(Locale.US, "%.0f", it) } ?: "–",
        formatDuration((summary.medianExtractMs + summary.medianSearchMs).toLong())
    )

    private fun percent(value: Double) = String.format(Locale.US, "%.0f %%", value * 100)
}

@Composable
private fun SummaryRow(cells: List<String>, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        cells.forEachIndexed { index, cell ->
            Text(
                text = cell,
                modifier = Modifier.weight(SummaryCells.weights[index]),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (bold) FontWeight.Bold else null
            )
        }
    }
}

@Composable
fun conditionLabel(condition: QueryCondition): String = stringResource(
    when (condition) {
        QueryCondition.OTHER -> R.string.benchmark_condition_other
        QueryCondition.FRONT -> R.string.benchmark_condition_front
        QueryCondition.TILT -> R.string.benchmark_condition_tilt
        QueryCondition.CLUTTER -> R.string.benchmark_condition_clutter
        QueryCondition.DARK -> R.string.benchmark_condition_dark
    }
)

fun coasterPhoto(coaster: Coaster) = if (coaster.frontUri.toString().isNotEmpty()) coaster.frontUri else coaster.backUri

private fun formatDuration(ms: Long): String {
    val seconds = ms / 1000
    return when {
        ms < 10_000 -> String.format(Locale.US, "%.1f s", ms / 1000.0)
        seconds < 60 -> "$seconds s"
        seconds < 3600 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
    }
}
