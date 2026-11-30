package cz.tonda2.podtacky.features.coaster.presentation.search

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import cz.tonda2.podtacky.R
import cz.tonda2.podtacky.core.data.createImageFile
import cz.tonda2.podtacky.core.presentation.FolderAndCoasterList
import cz.tonda2.podtacky.core.presentation.Screen
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun SearchScreen(
    navController: NavController,
    viewModel: SearchViewModel = koinViewModel()
) {
    val screenState by viewModel.screenStateStream.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Saveable, the activity can be recreated while the camera app is open
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = photoUri ?: return@rememberLauncherForActivityResult
        if (success) {
            navController.navigate(Screen.PhotoSearchScreen.route + "/" + Uri.encode(uri.toString()))
        } else {
            context.contentResolver.delete(uri, null, null)
        }
    }
    val takePicture = {
        photoUri = createImageFile(context).also { takePictureLauncher.launch(it) }
    }
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA) { granted ->
        if (granted) takePicture()
    }

    Scaffold(
        topBar = {
            SearchTopBar(
                screenState = screenState,
                onBackClick = { navController.navigateUp() },
                onQueryChange = viewModel::updateQuery,
                onClearClick = { viewModel.clear() },
                onSearchClick = {
                    viewModel.searchCoasters()
                },
                onPhotoSearchClick = {
                    if (cameraPermissionState.status.isGranted) {
                        takePicture()
                    } else {
                        cameraPermissionState.launchPermissionRequest()
                    }
                })
        }
    ) { paddingValues ->
        FolderAndCoasterList(
            folders = screenState.resultFolders,
            coasters = screenState.resultCoasters,
            showFolderOptions = false,
            emptyText = stringResource(R.string.nothing_found),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            onFolderClick = { folder ->
                navController.navigate(Screen.FolderScreen.route + "/${folder.folderUid}?${Screen.FolderScreen.SHOW_ADD_POPUP}=false")
            },
            onCoasterClick = { coaster ->
                navController.navigate(Screen.DetailScreen.route + "/${coaster.coasterId}")
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(
    screenState: SearchScreenState,
    onBackClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearClick: () -> Unit,
    onSearchClick: () -> Unit,
    onPhotoSearchClick: () -> Unit
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { onBackClick() }) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.back_button)
                )
            }
        },
        title = {
            TextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp),
                value = screenState.query,
                singleLine = true,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondary,
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                textStyle = MaterialTheme.typography.bodyMedium,
                trailingIcon = {
                    if (screenState.query.isNotEmpty()) {
                        IconButton(onClick = {
                            onClearClick()
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.clear_button),
                                tint = MaterialTheme.colorScheme.onSecondary,
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions.Default.copy(
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onSearchClick()
                    }
                )
            )
        },
        actions = {
            IconButton(onClick = onPhotoSearchClick) {
                Icon(
                    painter = painterResource(id = R.drawable.baseline_camera_alt_24),
                    contentDescription = stringResource(R.string.photo_search_button),
                    tint = MaterialTheme.colorScheme.onSecondary,
                )
            }
            IconButton(onClick = {
                onSearchClick()
            }) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.search_button),
                    tint = MaterialTheme.colorScheme.onSecondary,
                )
            }
        }
    )
}