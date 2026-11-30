package com.example

import com.example.domain.model.GitHubReleaseAsset
import com.example.domain.model.GitHubReleaseCheckState
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.GitHubRepoParser
import com.example.domain.model.LicenseType
import com.example.domain.model.OpenSourceLicenseCatalog
import com.example.domain.repository.GitHubReleaseRepository
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.UserPreferences
import com.example.presentation.about.AboutLicensesViewModel
import com.example.presentation.about.AboutTab
import com.example.presentation.about.LicenseFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AboutAndLicensesTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun parseGitHubRepoSlug_normalizesValidInputsAndRejectsInvalid() {
    assertEquals("octocat/droidpulse", GitHubRepoParser.parseGitHubRepoSlug("octocat/droidpulse"))
    assertEquals(
      "octocat/droidpulse",
      GitHubRepoParser.parseGitHubRepoSlug("https://github.com/octocat/droidpulse"),
    )
    assertEquals(
      "octocat/droidpulse",
      GitHubRepoParser.parseGitHubRepoSlug("https://github.com/octocat/droidpulse/releases/latest"),
    )
    assertEquals(
      "octocat/droidpulse",
      GitHubRepoParser.parseGitHubRepoSlug("http://www.github.com/octocat/droidpulse.git/"),
    )
    assertNull(GitHubRepoParser.parseGitHubRepoSlug(""))
    assertNull(GitHubRepoParser.parseGitHubRepoSlug("just-one-segment"))
    assertNull(GitHubRepoParser.parseGitHubRepoSlug("https://example.com/octocat/droidpulse"))
    assertNull(GitHubRepoParser.parseGitHubRepoSlug("../etc"))
  }

  @Test
  fun openSourceLicenseCatalog_containsRequiredRuntimeAndFontAttributions() {
    val libs = OpenSourceLicenseCatalog.libraries
    assertTrue(libs.size >= 14)
    assertTrue(libs.any { it.licenseType == LicenseType.APACHE_2_0 && it.name.contains("Compose") })
    assertTrue(libs.any { it.licenseType == LicenseType.APACHE_2_0 && it.artifact.contains("firebase-ai-ondevice") })
    assertTrue(libs.any { it.licenseType == LicenseType.OFL_1_1 })
    assertTrue(libs.all { it.projectUrl.startsWith("https://") && it.copyrightNotice.isNotBlank() })
  }

  @Test
  fun viewModel_savesValidGitHubRepoAndFetchesLatestRelease() = runTest {
    val fakePrefs = FakePreferencesRepo()
    val fakeGitHub = FakeGitHubReleaseRepo(
      result = Result.success(
        GitHubReleaseInfo(
          tagName = "v1.2.0",
          title = "DroidPulse v1.2.0",
          bodySummary = "Signed release APK with Gemini Nano 4 support",
          htmlUrl = "https://github.com/octocat/droidpulse/releases/tag/v1.2.0",
          publishedAt = "2026-11-30",
          apkAssets = listOf(
            GitHubReleaseAsset(
              name = "droidpulse-v1.2.0-release.apk",
              sizeBytes = 14_500_000L,
              downloadUrl = "https://github.com/octocat/droidpulse/releases/download/v1.2.0/droidpulse-v1.2.0-release.apk",
              downloadCount = 42,
            ),
          ),
        ),
      ),
    )

    val viewModel = AboutLicensesViewModel(fakePrefs, fakeGitHub)
    advanceUntilIdle()

    viewModel.onRepoInputChange("https://github.com/octocat/droidpulse/")
    viewModel.saveRepoAndCheck()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals("octocat/droidpulse", state.savedRepoSlug)
    assertNull(state.repoInputError)
    val loaded = state.releaseCheckState as? GitHubReleaseCheckState.Loaded
    assertNotNull(loaded)
    assertEquals("v1.2.0", loaded!!.release.tagName)
    assertEquals(1, loaded.release.apkAssets.size)
  }

  @Test
  fun viewModel_filtersOpenSourceLicensesBySearchAndLicenseType() = runTest {
    val viewModel = AboutLicensesViewModel(FakePreferencesRepo(), FakeGitHubReleaseRepo(Result.success(null)))
    advanceUntilIdle()

    viewModel.selectTab(AboutTab.OPEN_SOURCE_LICENSES)
    viewModel.selectLicenseFilter(LicenseFilter.OFL_1_1)
    assertTrue(viewModel.uiState.value.filteredLibraries.all { it.licenseType == LicenseType.OFL_1_1 })
    assertEquals(1, viewModel.uiState.value.filteredLibraries.size)

    viewModel.selectLicenseFilter(LicenseFilter.ALL)
    viewModel.onLicenseSearchChange("Vico")
    assertEquals(1, viewModel.uiState.value.filteredLibraries.size)
    assertEquals("vico-charts", viewModel.uiState.value.filteredLibraries.first().id)
  }

  private class FakePreferencesRepo : PreferencesRepository {
    private val state = MutableStateFlow(UserPreferences())
    override val preferencesFlow: Flow<UserPreferences> = state

    override suspend fun setBackgroundMonitorEnabled(enabled: Boolean) {
      state.value = state.value.copy(backgroundMonitorEnabled = enabled)
    }

    override suspend fun setDynamicColorEnabled(enabled: Boolean) {
      state.value = state.value.copy(dynamicColorEnabled = enabled)
    }

    override suspend fun setDarkThemeEnabled(enabled: Boolean) {
      state.value = state.value.copy(darkThemeEnabled = enabled)
    }

    override suspend fun setDataSaverEnabled(enabled: Boolean) {
      state.value = state.value.copy(dataSaverEnabled = enabled)
    }

    override suspend fun applySyncedPreferences(preferences: UserPreferences) {
      state.value = preferences
    }

    override suspend fun dismissUsageCard() {
      state.value = state.value.copy(dismissedUsageCard = true)
    }

    override suspend fun dismissNotificationCard() {
      state.value = state.value.copy(dismissedNotificationCard = true)
    }

    override suspend fun dismissBatteryCard() {
      state.value = state.value.copy(dismissedBatteryCard = true)
    }

    override suspend fun setGitHubRepoSlug(slug: String) {
      state.value = state.value.copy(githubRepoSlug = slug)
    }

    override suspend fun applySyncedPreferencesLocally(preferences: UserPreferences) {
      state.value = preferences
    }
  }

  private class FakeGitHubReleaseRepo(
    private val result: Result<GitHubReleaseInfo?>,
  ) : GitHubReleaseRepository {
    override suspend fun fetchLatestRelease(repoSlug: String): Result<GitHubReleaseInfo?> = result
  }
}
