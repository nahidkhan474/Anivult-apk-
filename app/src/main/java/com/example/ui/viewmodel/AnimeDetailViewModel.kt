package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.data.AnimeRepository
import com.example.data.FullAnimeDetail
import com.example.data.api.EpisodeItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AnimeDetailViewModel(
    val malId: Int,
    initialSlug: String? = null,
    private val animeRepo: AnimeRepository
) : ViewModel() {

    private var currentSlug: String? = initialSlug?.takeIf { it.isNotBlank() }
    private var loadJob: Job? = null

    private val _detailState = MutableStateFlow<UiState<FullAnimeDetail>>(UiState.Loading)
    val detailState: StateFlow<UiState<FullAnimeDetail>> = _detailState.asStateFlow()

    private val _episodesState = MutableStateFlow<UiState<List<EpisodeItem>>>(UiState.Loading)
    val episodesState: StateFlow<UiState<List<EpisodeItem>>> = _episodesState.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<Int, String>>(emptyMap())
    val thumbnails: StateFlow<Map<Int, String>> = _thumbnails.asStateFlow()

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _detailState.value = UiState.Loading
            _episodesState.value = UiState.Loading
            animeRepo.getAnimeDetail(malId = malId, slugHint = currentSlug)
                .onSuccess { detail ->
                    currentSlug = detail.slug
                    _detailState.value = UiState.Success(detail)
                    _episodesState.value = UiState.Success(detail.episodes)
                    _thumbnails.value = detail.episodes
                        .mapNotNull { ep -> ep.thumbnail?.let { ep.number to it } }
                        .toMap()
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _detailState.value = UiState.Error(
                        err.localizedMessage ?: "Could not load anime details."
                    )
                }
        }
    }

    override fun onCleared() {
        loadJob?.cancel()
        super.onCleared()
    }
}
