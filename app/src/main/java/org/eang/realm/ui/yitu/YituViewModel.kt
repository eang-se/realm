package org.eang.realm.ui.yitu

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.data.model.ImageSource
import org.eang.realm.data.model.SourceChannel
import org.eang.realm.data.model.YituImage
import org.eang.realm.data.repository.YituRepository

data class YituFeedUiState(
    val sources: List<ImageSource> = emptyList(),
    val selectedSource: ImageSource,
    val visibleChannels: List<SourceChannel> = emptyList(),
    val selectedChannel: SourceChannel,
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
        val allSources = repository.getSources()
        val savedSourceId = PreferencesManager.getLastYituSource(ctx)
        val initialSource = allSources.firstOrNull { it.id == savedSourceId } ?: allSources.first()
        val visibleChs = repository.getVisibleChannels(initialSource, r18)
        val savedChKey = PreferencesManager.getLastYituCategory(ctx)
        val initialCh = visibleChs.firstOrNull { it.key == savedChKey } ?: visibleChs.first()

        _uiState = MutableStateFlow(
            YituFeedUiState(
                sources = allSources,
                selectedSource = initialSource,
                visibleChannels = visibleChs,
                selectedChannel = initialCh,
                r18Unlocked = r18,
                favoriteUrls = PreferencesManager.getYituFavorites(ctx).map { it.imageUrl }.toSet()
            )
        )
        uiState = _uiState.asStateFlow()
        refresh()
    }

    fun selectSource(source: ImageSource) {
        val ctx = getApplication<Application>()
        PreferencesManager.setLastYituSource(ctx, source.id)
        val visibleChs = repository.getVisibleChannels(source, _uiState.value.r18Unlocked)
        val firstCh = visibleChs.first()
        PreferencesManager.setLastYituCategory(ctx, firstCh.key)
        _uiState.update {
            it.copy(
                selectedSource = source,
                visibleChannels = visibleChs,
                selectedChannel = firstCh,
                items = emptyList(),
                errorMessage = null
            )
        }
        refresh()
    }

    fun selectChannel(channel: SourceChannel) {
        val ctx = getApplication<Application>()
        PreferencesManager.setLastYituCategory(ctx, channel.key)
        _uiState.update {
            it.copy(selectedChannel = channel, items = emptyList(), errorMessage = null)
        }
        refresh()
    }

    fun setR18Unlocked(unlocked: Boolean) {
        val ctx = getApplication<Application>()
        PreferencesManager.setR18Unlocked(ctx, unlocked)
        val cur = _uiState.value
        val newChs = repository.getVisibleChannels(cur.selectedSource, unlocked)
        val newSelectedCh = if (!unlocked && cur.selectedChannel.isR18) {
            newChs.first()
        } else {
            cur.selectedChannel
        }
        _uiState.update {
            it.copy(
                r18Unlocked = unlocked,
                visibleChannels = newChs,
                items = if (cur.selectedChannel != newSelectedCh) emptyList() else it.items,
                selectedChannel = newSelectedCh
            )
        }
        if (newSelectedCh != cur.selectedChannel) {
            PreferencesManager.setLastYituCategory(ctx, newSelectedCh.key)
            refresh()
        }
    }

    fun refresh() {
        loadJob?.cancel()
        val state = _uiState.value
        _uiState.update { it.copy(isRefreshing = true, isLoadingMore = false, errorMessage = null) }
        loadJob = viewModelScope.launch {
            runCatching {
                repository.fetchBatch(state.selectedSource.id, state.selectedChannel.key, count = 8)
            }.onSuccess { batch ->
                _uiState.update { cur ->
                    cur.copy(items = batch, isRefreshing = false, errorMessage = null)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val hint = if (state.selectedSource.needsProxy) {
                    "该图源位于海外，需代理访问（${err.message ?: "连接失败"}）"
                } else {
                    err.message ?: "加载失败，请切换图源或重试"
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
                repository.fetchBatch(state.selectedSource.id, state.selectedChannel.key, count = 6)
            }.onSuccess { more ->
                _uiState.update { cur ->
                    val existingUrls = cur.items.map { it.imageUrl }.toSet()
                    val merged = cur.items + more.distinctBy { it.imageUrl }.filterNot { it.imageUrl in existingUrls }
                    cur.copy(items = merged, isLoadingMore = false)
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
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
