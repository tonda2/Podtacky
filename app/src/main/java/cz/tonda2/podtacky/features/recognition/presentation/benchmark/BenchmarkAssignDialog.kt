package cz.tonda2.podtacky.features.recognition.presentation.benchmark

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.features.coaster.data.db.normalizeForSearch
import cz.tonda2.podtacky.features.coaster.domain.Coaster
import cz.tonda2.podtacky.features.recognition.domain.QueryCondition

/** Picks the coaster that is on a test photo, or marks it as a coaster that is not in the collection. */
@Composable
fun BenchmarkAssignDialog(
    row: BenchmarkPhotoRow,
    coasters: List<Coaster>,
    condition: QueryCondition,
    onConditionSelect: (QueryCondition) -> Unit,
    onCoasterSelect: (Coaster) -> Unit,
    onNegativeSelect: () -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember(row.photo.fileName) { mutableStateOf("") }
    val shown = remember(coasters, filter) {
        val query = filter.trim().normalizeForSearch()
        coasters.filter { coaster ->
            query.isEmpty() || "${coaster.brewery} ${coaster.description} ${coaster.city}".normalizeForSearch().contains(query)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = stringResource(R.string.benchmark_assign_title), style = MaterialTheme.typography.titleMedium)
                AsyncImage(
                    model = row.file,
                    contentDescription = stringResource(R.string.benchmark_photo_cd),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QueryCondition.entries.forEach { option ->
                        FilterChip(
                            selected = option == condition,
                            onClick = { onConditionSelect(option) },
                            label = { Text(conditionLabel(option)) }
                        )
                    }
                }

                OutlinedButton(onClick = onNegativeSelect, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.benchmark_assign_negative))
                }

                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    singleLine = true,
                    placeholder = { Text(text = stringResource(R.string.benchmark_assign_filter)) },
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(shown, key = { it.coasterId }) { coaster ->
                        val selected = coaster.coasterId == row.coaster?.coasterId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                                .clickable { onCoasterSelect(coaster) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = coasterPhoto(coaster),
                                contentDescription = coaster.brewery,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp)
                            )
                            Column {
                                Text(text = coaster.brewery, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = coaster.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(text = stringResource(R.string.benchmark_assign_close))
                }
            }
        }
    }
}
