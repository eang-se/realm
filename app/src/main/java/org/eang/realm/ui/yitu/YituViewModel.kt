package org.eang.realm.ui.yitu

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.data.model.ImageSource
import org.eang.realm.data.model.YituImage
import org.eang.realm.data.repository.YituRepository

data class YituFeedUiState(
    val sources: List<ImageSource> = emptyList(),
    val selectedSource: ImageSource,
    val selectedR10Tag: String = "所有分类",
    val r18Unlocked: Boolean = false,
    val items: List<YituImage> = emptyList(),
    val favoriteUrls: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null
)

class YituViewModel(application: Application) : AndroidViewModel(application) {

    val repository = YituRepository()
    private var loadJob: Job? = null

    private val _uiState: MutableStateFlow<YituFeedUiState>
    val uiState: StateFlow<YituFeedUiState>

    init {
        val ctx = application.applicationContext
        val r18 = PreferencesManager.isR18Unlocked(ctx)
        val visibleSources = repository.getSources(r18)
        val savedId = PreferencesManager.getLastYituSource(ctx)
        val initialSource = visibleSources.firstOrNull { it.id == savedId } ?: visibleSources.first()
        val savedTag = PreferencesManager.getLastR10Tag(ctx)

        _uiState = MutableStateFlow(
            YituFeedUiState(
                sources = visibleSources,
                selectedSource = initialSource,
                selectedR10Tag = savedTag,
                r18Unlocked = r18,
                favoriteUrls = PreferencesManager.getYituFavorites(ctx).map { it.imageUrl }.toSet()
            )
        )
        uiState = _uiState.asStateFlow()
        refresh()
    }

    fun selectSource(source: ImageSource) {
        PreferencesManager.setLastYituSource(getApplication(), source.id)
        _uiState.update { it.copy(selectedSource = source, items = emptyList(), errorMessage = null) }
        refresh()
    }

    fun selectR10Tag(tag: String) {
        PreferencesManager.setLastR10Tag(getApplication(), tag)
        _uiState.update { it.copy(selectedR10Tag = tag, items = emptyList(), errorMessage = null) }
        if (_uiState.value.selectedSource.id == "r10086") {
            refresh()
        }
    }

    fun setR18Unlocked(unlocked: Boolean) {
        val ctx = getApplication<Application>()
        PreferencesManager.setR18Unlocked(ctx, unlocked)
        val newSources = repository.getSources(unlocked)
        val current = _uiState.value.selectedSource
        val fallback = if (!unlocked && current.isR18) newSources.first() else current
        _uiState.update {
            it.copy(
                r18Unlocked = unlocked,
                sources = newSources,
                selectedSource = fallback
            )
        }
        if (fallback != current) {
            PreferencesManager.setLastYituSource(ctx, fallback.id)
            refresh()
        }
    }

    fun refresh() {
        loadJob?.cancel()
        val state = _uiState.value
        _uiState.update { it.copy(isRefreshing = true, isLoadingMore = false, errorMessage = null) }
        loadJob = viewModelScope.launch {
            runCatching {
                repository.fetchBatch(state.selectedSource.id, state.selectedR10Tag, count = 8)
            }.onSuccess { batch ->
                _uiState.update { cur ->
                    cur.copy(
                        items = batch,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                val hint = if (state.selectedSource.needsProxy) {
                    "该图源位于海外，需代理访问（${err.message ?: "连接失败"}）"
                } else {
                    err.message ?: "加载失败"
                }
                _uiState.update { cur ->
                    cur.copy(isRefreshing = false, errorMessage = hint)
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isRefreshing || state.isLoadingMore) return
        if (state.selectedSource.id == "bing") return
        _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
        loadJob = viewModelScope.launch {
            runCatching {
                repository.fetchBatch(state.selectedSource.id, state.selectedR10Tag, count = 6)
            }.onSuccess { more ->
                _uiState.update { cur ->
                    val existingUrls = cur.items.map { it.imageUrl }.toSet()
                    val merged = cur.items + more.filterNot { it.imageUrl in existingUrls }
                    cur.copy(items = merged, isLoadingMore = false)
                }
            }.onFailure {
                _uiState.update { cur -> cur.copy(isLoadingMore = false) }
            }
        }
    }

    fun toggleFavorite(image: YituImage): Boolean {
        val ctx = getApplication<Application>()
        val added = PreferencesManager.toggleYituFavorite(ctx, image)
        refreshFavoriteSet()
        return added
    }

    fun refreshFavoriteSet() {
        val urls = PreferencesManager.getYituFavorites(getApplication()).map { it.imageUrl }.toSet()
        _uiState.update { it.copy(favoriteUrls = urls) }
    }
}
