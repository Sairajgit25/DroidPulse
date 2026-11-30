package com.example.presentation.about

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.GitHubReleaseCheckState
import com.example.domain.model.GitHubRepoParser
import com.example.domain.model.LicenseType
import com.example.domain.model.OpenSourceLibrary
import com.example.domain.model.OpenSourceLicenseCatalog
import com.example.domain.repository.GitHubReleaseRepository
import com.example.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AboutTab {
  GITHUB_APK,
  OPEN_SOURCE_LICENSES,
}

enum class LicenseFilter(val label: String) {
  ALL("All"),
  APACHE_2_0("Apache 2.0"),
  OFL_1_1("OFL 1.1"),
  OTHER("MIT / EPL"),
  DEV_TEST("Test / Build"),
}

@Immutable
data class AboutLicensesUiState(
  val activeTab: AboutTab = AboutTab.GITHUB_APK,
  val savedRepoSlug: String = "",
  val repoInput: String = "",
  val repoInputError: String? = null,
  val releaseCheckState: GitHubReleaseCheckState = GitHubReleaseCheckState.Idle,
  val licenseSearchQuery: String = "",
  val selectedFilter: LicenseFilter = LicenseFilter.ALL,
  val allLibraries: List<OpenSourceLibrary> = OpenSourceLicenseCatalog.libraries,
  val filteredLibraries: List<OpenSourceLibrary> = OpenSourceLicenseCatalog.libraries,
  val selectedLibrary: OpenSourceLibrary? = null,
) {
  val effectiveRepoSlug: String?
    get() = GitHubRepoParser.parseGitHubRepoSlug(repoInput.ifBlank { savedRepoSlug })

  val apacheCount: Int
    get() = allLibraries.count { it.licenseType == LicenseType.APACHE_2_0 }

  val oflCount: Int
    get() = allLibraries.count { it.licenseType == LicenseType.OFL_1_1 }

  val otherCount: Int
    get() = allLibraries.count {
      it.licenseType == LicenseType.MIT || it.licenseType == LicenseType.EPL_1_0
    }
}

@HiltViewModel
class AboutLicensesViewModel @Inject constructor(
  private val preferencesRepository: PreferencesRepository,
  private val gitHubReleaseRepository: GitHubReleaseRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AboutLicensesUiState())
  val uiState: StateFlow<AboutLicensesUiState> = _uiState.asStateFlow()

  private var initializedFromRoute = false

  init {
    viewModelScope.launch {
      preferencesRepository.preferencesFlow
        .map { it.githubRepoSlug }
        .distinctUntilChanged()
        .collect { savedSlug ->
          _uiState.update { state ->
            val nextInput = if (state.repoInput.isBlank() || state.repoInput == state.savedRepoSlug) {
              savedSlug
            } else {
              state.repoInput
            }
            state.copy(
              savedRepoSlug = savedSlug,
              repoInput = nextInput,
            )
          }
        }
    }
  }

  fun applyInitialTab(tabIndex: Int) {
    if (initializedFromRoute) return
    initializedFromRoute = true
    val tab = if (tabIndex == AboutTab.OPEN_SOURCE_LICENSES.ordinal) {
      AboutTab.OPEN_SOURCE_LICENSES
    } else {
      AboutTab.GITHUB_APK
    }
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun selectTab(tab: AboutTab) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun onRepoInputChange(input: String) {
    _uiState.update {
      it.copy(
        repoInput = input,
        repoInputError = null,
      )
    }
  }

  fun saveRepoAndCheck() {
    val raw = _uiState.value.repoInput
    val normalized = GitHubRepoParser.parseGitHubRepoSlug(raw)
    if (normalized == null) {
      _uiState.update {
        it.copy(
          repoInputError = "Enter a valid GitHub repo (e.g. owner/droidpulse or https://github.com/owner/droidpulse).",
        )
      }
      return
    }
    _uiState.update {
      it.copy(
        repoInput = normalized,
        savedRepoSlug = normalized,
        repoInputError = null,
      )
    }
    viewModelScope.launch {
      preferencesRepository.setGitHubRepoSlug(normalized)
      fetchLatestReleaseInternal(normalized)
    }
  }

  fun clearRepoSlug() {
    _uiState.update {
      it.copy(
        repoInput = "",
        savedRepoSlug = "",
        repoInputError = null,
        releaseCheckState = GitHubReleaseCheckState.Idle,
      )
    }
    viewModelScope.launch {
      preferencesRepository.setGitHubRepoSlug("")
    }
  }

  fun checkLatestRelease() {
    val candidate = _uiState.value.effectiveRepoSlug
    if (candidate == null) {
      _uiState.update {
        it.copy(
          repoInputError = "Save a valid GitHub repository (owner/repo) first.",
        )
      }
      return
    }
    viewModelScope.launch {
      if (candidate != _uiState.value.savedRepoSlug) {
        preferencesRepository.setGitHubRepoSlug(candidate)
      }
      fetchLatestReleaseInternal(candidate)
    }
  }

  private suspend fun fetchLatestReleaseInternal(repoSlug: String) {
    _uiState.update { it.copy(releaseCheckState = GitHubReleaseCheckState.Loading) }
    gitHubReleaseRepository.fetchLatestRelease(repoSlug)
      .onSuccess { release ->
        _uiState.update {
          it.copy(
            releaseCheckState = if (release == null) {
              GitHubReleaseCheckState.NotPublishedYet(repoSlug)
            } else {
              GitHubReleaseCheckState.Loaded(release)
            },
          )
        }
      }
      .onFailure { err ->
        _uiState.update {
          it.copy(
            releaseCheckState = GitHubReleaseCheckState.Error(
              err.message ?: "Unable to reach GitHub Releases right now.",
            ),
          )
        }
      }
  }

  fun onLicenseSearchChange(query: String) {
    _uiState.update { state ->
      state.copy(
        licenseSearchQuery = query,
        filteredLibraries = filterLibraries(state.allLibraries, query, state.selectedFilter),
      )
    }
  }

  fun selectLicenseFilter(filter: LicenseFilter) {
    _uiState.update { state ->
      state.copy(
        selectedFilter = filter,
        filteredLibraries = filterLibraries(state.allLibraries, state.licenseSearchQuery, filter),
      )
    }
  }

  fun openLibraryDetail(library: OpenSourceLibrary) {
    _uiState.update { it.copy(selectedLibrary = library) }
  }

  fun dismissLibraryDetail() {
    _uiState.update { it.copy(selectedLibrary = null) }
  }

  companion object {
    internal fun filterLibraries(
      libraries: List<OpenSourceLibrary>,
      query: String,
      filter: LicenseFilter,
    ): List<OpenSourceLibrary> {
      val trimmed = query.trim()
      return libraries.filter { lib ->
        val matchesFilter = when (filter) {
          LicenseFilter.ALL -> true
          LicenseFilter.APACHE_2_0 -> lib.licenseType == LicenseType.APACHE_2_0
          LicenseFilter.OFL_1_1 -> lib.licenseType == LicenseType.OFL_1_1
          LicenseFilter.OTHER -> lib.licenseType == LicenseType.MIT || lib.licenseType == LicenseType.EPL_1_0
          LicenseFilter.DEV_TEST -> lib.isDevOrTestOnly
        }
        val matchesQuery = trimmed.isEmpty() ||
          lib.name.contains(trimmed, ignoreCase = true) ||
          lib.author.contains(trimmed, ignoreCase = true) ||
          lib.artifact.contains(trimmed, ignoreCase = true) ||
          lib.licenseType.shortLabel.contains(trimmed, ignoreCase = true)
        matchesFilter && matchesQuery
      }
    }
  }
}
