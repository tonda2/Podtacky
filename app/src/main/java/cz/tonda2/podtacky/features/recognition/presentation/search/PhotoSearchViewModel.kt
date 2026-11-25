package cz.tonda2.podtacky.features.recognition.presentation.search

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import cz.tonda2.podtacky.core.presentation.Screen
import cz.tonda2.podtacky.features.recognition.data.CoasterMatch
import cz.tonda2.podtacky.features.recognition.data.PhotoSearchEngine
import cz.tonda2.podtacky.features.recognition.data.SearchSettings
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.SearchConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhotoSearchViewModel(
    savedStateHandle: SavedStateHandle,
    application: Application,
    private val searchEngine: PhotoSearchEngine,
    settings: SearchSettings
    ) : AndroidViewModel(application) {

    private val photoUri: Uri = savedStateHandle.get<String>(Screen.PhotoSearchScreen.URI)?.toUri() ?: Uri.EMPTY

    private val _screenStateStream = MutableStateFlow(PhotoSearchScreenState(photoUri = photoUri, config = settings.config.value))
    val screenStateStream = _screenStateStream.asStateFlow()

    init {
        // The parameters come from the search settings, so the search can start right away
        search()
    }

    private fun search() {
        viewModelScope.launch {
            _screenStateStream.update { it.copy(loading = true) }
            val config = _screenStateStream.value.config
            val results = withContext(Dispatchers.Default) {
                runCatching { searchEngine.search(photoUri, config) }
            }
            _screenStateStream.update { current ->
                results.fold(
                    onSuccess = {
                        current.copy(results = it.matches, extractMs = it.extractMs, searchMs = it.searchMs, loading = false)
                    },
                    onFailure = { current.copy(results = emptyList(), extractMs = null, searchMs = null, loading = false) }
                )
            }
        }
    }

    fun selectMethod(method: FeatureMethod) {
        _screenStateStream.update { it.copy(config = it.config.copy(method = method)) }
        search()
    }

    override fun onCleared() {
        // The photo is only needed for this search
        if (photoUri != Uri.EMPTY) {
            getApplication<Application>().contentResolver.delete(photoUri, null, null)
        }
    }
}

data class PhotoSearchScreenState(
    val photoUri: Uri = Uri.EMPTY,
    /** Starts from the search settings, the method can be switched on the screen for this search only. */
    val config: SearchConfig = SearchConfig(),
    val results: List<CoasterMatch> = emptyList(),
    val extractMs: Long? = null,
    val searchMs: Long? = null,
    val loading: Boolean = false
)
