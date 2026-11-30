package com.example.presentation.audit

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AccessRiskLevel
import com.example.domain.model.AuditedAppPermissions
import com.example.domain.model.PermissionAuditReport
import com.example.domain.model.PermissionRiskCategory
import com.example.domain.model.RiskCategoryBreakdown
import com.example.domain.repository.AiAdvisorRepository
import com.example.domain.repository.RemoteConfigRepository
import com.example.domain.usecase.RunPermissionAuditUseCase
import com.example.presentation.ai.RiskExplanationSheetState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuditViewMode {
  APPS_BY_RISK,
  RISK_CATEGORIES,
}

@Immutable
data class PermissionAuditUiState(
  val isScanning: Boolean = true,
  val report: PermissionAuditReport? = null,
  val errorMessage: String? = null,
  val selectedRiskFilter: AccessRiskLevel? = null,
  val selectedCategoryFilter: PermissionRiskCategory? = null,
  val viewMode: AuditViewMode = AuditViewMode.APPS_BY_RISK,
  val includeSystemApps: Boolean = false,
  val grantedOnly: Boolean = false,
  val searchQuery: String = "",
  val expandedPackages: Set<String> = emptySet(),
  val visibleApps: List<AuditedAppPermissions> = emptyList(),
  val visibleCategories: List<RiskCategoryBreakdown> = emptyList(),
  val filteredRiskCounts: Map<AccessRiskLevel, Int> = emptyMap(),
  val riskExplanationSheet: RiskExplanationSheetState = RiskExplanationSheetState.Hidden,
  val aiAdvisorEnabled: Boolean = true,
)

sealed interface PermissionAuditEvent {
  data object RunScan : PermissionAuditEvent
  data class SearchChanged(val query: String) : PermissionAuditEvent
  data class SelectRiskFilter(val riskLevel: AccessRiskLevel?) : PermissionAuditEvent
  data class SelectCategoryFilter(val category: PermissionRiskCategory?) : PermissionAuditEvent
  data class SelectViewMode(val mode: AuditViewMode) : PermissionAuditEvent
  data object ToggleIncludeSystemApps : PermissionAuditEvent
  data object ToggleGrantedOnly : PermissionAuditEvent
  data class ToggleExpandApp(val packageName: String) : PermissionAuditEvent
  data class InspectPackage(val packageName: String) : PermissionAuditEvent
  data class OpenSystemSettings(val packageName: String) : PermissionAuditEvent
  data class ExplainAppRisk(val app: AuditedAppPermissions) : PermissionAuditEvent
  data object RetryRiskExplanation : PermissionAuditEvent
  data object DismissRiskExplanation : PermissionAuditEvent
}

sealed interface PermissionAuditEffect {
  data class NavigateToProcessInspector(val packageName: String) : PermissionAuditEffect
  data class LaunchAppSettings(val packageName: String) : PermissionAuditEffect
}

@HiltViewModel
class PermissionAuditViewModel @Inject constructor(
  private val runPermissionAuditUseCase: RunPermissionAuditUseCase,
  private val aiAdvisorRepository: AiAdvisorRepository,
  private val remoteConfigRepository: RemoteConfigRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    PermissionAuditUiState(
      aiAdvisorEnabled = remoteConfigRepository.policyFlow.value.featureAiAdvisorEnabled,
    ),
  )
  val uiState: StateFlow<PermissionAuditUiState> = _uiState.asStateFlow()

  private var lastExplainedApp: AuditedAppPermissions? = null
  private var explainJob: Job? = null

  private val _effects = Channel<PermissionAuditEffect>(Channel.BUFFERED)
  val effects: Flow<PermissionAuditEffect> = _effects.receiveAsFlow()

  init {
    runScan()
  }

  fun onEvent(event: PermissionAuditEvent) {
    when (event) {
      PermissionAuditEvent.RunScan -> runScan()
      is PermissionAuditEvent.SearchChanged -> updateAndFilter {
        it.copy(searchQuery = event.query)
      }
      is PermissionAuditEvent.SelectRiskFilter -> updateAndFilter { current ->
        val next = if (current.selectedRiskFilter == event.riskLevel) null else event.riskLevel
        current.copy(selectedRiskFilter = next, viewMode = AuditViewMode.APPS_BY_RISK)
      }
      is PermissionAuditEvent.SelectCategoryFilter -> updateAndFilter { current ->
        val next = if (current.selectedCategoryFilter == event.category) null else event.category
        current.copy(selectedCategoryFilter = next, viewMode = AuditViewMode.APPS_BY_RISK)
      }
      is PermissionAuditEvent.SelectViewMode -> updateAndFilter {
        it.copy(viewMode = event.mode)
      }
      PermissionAuditEvent.ToggleIncludeSystemApps -> updateAndFilter {
        it.copy(includeSystemApps = !it.includeSystemApps)
      }
      PermissionAuditEvent.ToggleGrantedOnly -> updateAndFilter {
        it.copy(grantedOnly = !it.grantedOnly)
      }
      is PermissionAuditEvent.ToggleExpandApp -> _uiState.update { current ->
        val next = current.expandedPackages.toMutableSet()
        if (!next.add(event.packageName)) next.remove(event.packageName)
        current.copy(expandedPackages = next)
      }
      is PermissionAuditEvent.InspectPackage -> {
        _effects.trySend(PermissionAuditEffect.NavigateToProcessInspector(event.packageName))
      }
      is PermissionAuditEvent.OpenSystemSettings -> {
        _effects.trySend(PermissionAuditEffect.LaunchAppSettings(event.packageName))
      }
      is PermissionAuditEvent.ExplainAppRisk -> explainRisk(event.app)
      PermissionAuditEvent.RetryRiskExplanation -> lastExplainedApp?.let { explainRisk(it) }
      PermissionAuditEvent.DismissRiskExplanation -> {
        explainJob?.cancel()
        _uiState.update { it.copy(riskExplanationSheet = RiskExplanationSheetState.Hidden) }
      }
    }
  }

  private fun explainRisk(app: AuditedAppPermissions) {
    lastExplainedApp = app
    explainJob?.cancel()
    explainJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          riskExplanationSheet = RiskExplanationSheetState.Loading(
            appName = app.appName,
            packageName = app.packageName,
            riskLabel = "${app.riskLevel.label} · ${app.riskScore}",
          ),
        )
      }
      try {
        val policy = remoteConfigRepository.policyFlow.value
        val result = aiAdvisorRepository.explainAppRisk(
          appName = app.appName,
          riskLevelLabel = app.riskLevel.label,
          riskScore = app.riskScore,
          isSideloaded = app.isSideloaded,
          categories = app.topCategories.map { it.title },
          grantedPermissions = app.dangerousPermissions.filter { it.isGranted }.map { it.shortName },
          reasonSummary = app.riskSummary,
          preferOnDevice = policy.aiPreferOnDeviceEnabled,
        )
        result.onSuccess { explanation ->
          _uiState.update {
            it.copy(
              riskExplanationSheet = RiskExplanationSheetState.Ready(
                packageName = app.packageName,
                result = explanation,
              ),
            )
          }
        }.onFailure { err ->
          _uiState.update {
            it.copy(
              riskExplanationSheet = RiskExplanationSheetState.Error(
                appName = app.appName,
                packageName = app.packageName,
                riskLabel = "${app.riskLevel.label} · ${app.riskScore}",
                message = err.localizedMessage ?: "Unable to generate AI risk explanation.",
              ),
            )
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      }
    }
  }

  private fun runScan() {
    viewModelScope.launch {
      _uiState.update { it.copy(isScanning = true, errorMessage = null) }
      try {
        // Scan all installed packages once so toggling Include System is instant without re-querying PackageManager
        val report = runPermissionAuditUseCase(includeSystemApps = true)
        updateAndFilter { state ->
          state.copy(
            isScanning = false,
            report = report,
            errorMessage = null,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            isScanning = false,
            errorMessage = t.message ?: "Unable to complete permission audit scan.",
          )
        }
      }
    }
  }

  private fun updateAndFilter(transform: (PermissionAuditUiState) -> PermissionAuditUiState) {
    _uiState.update { current ->
      val updated = transform(current)
      val report = updated.report ?: return@update updated

      val baseScopeApps = report.auditedApps.filter { app ->
        (updated.includeSystemApps || !app.isSystemApp) &&
          (!updated.grantedOnly || app.grantedDangerousCount > 0)
      }

      val riskCounts = AccessRiskLevel.entries.associateWith { level ->
        baseScopeApps.count { it.riskLevel == level }
      }

      val query = updated.searchQuery.trim()
      val filteredApps = baseScopeApps.filter { app ->
        val matchesRisk = updated.selectedRiskFilter == null || app.riskLevel == updated.selectedRiskFilter
        val matchesCategory = updated.selectedCategoryFilter == null ||
          app.dangerousPermissions.any { it.category == updated.selectedCategoryFilter }
        val matchesQuery = query.isEmpty() ||
          app.appName.contains(query, ignoreCase = true) ||
          app.packageName.contains(query, ignoreCase = true) ||
          app.dangerousPermissions.any {
            it.shortName.contains(query, ignoreCase = true) ||
              it.permissionName.contains(query, ignoreCase = true) ||
              it.category.title.contains(query, ignoreCase = true)
          }
        matchesRisk && matchesCategory && matchesQuery
      }

      val filteredCategories = PermissionRiskCategory.entries.mapNotNull { category ->
        val matchingApps = baseScopeApps.filter { app ->
          app.dangerousPermissions.any { perm ->
            perm.category == category && (!updated.grantedOnly || perm.isGranted)
          }
        }.filter { app ->
          query.isEmpty() ||
            category.title.contains(query, ignoreCase = true) ||
            app.appName.contains(query, ignoreCase = true) ||
            app.packageName.contains(query, ignoreCase = true)
        }

        if (matchingApps.isEmpty()) {
          null
        } else {
          val grantedAppsCount = matchingApps.count { app ->
            app.dangerousPermissions.any { it.category == category && it.isGranted }
          }
          val highest = matchingApps.maxByOrNull { it.riskLevel.priority }?.riskLevel ?: AccessRiskLevel.LOW
          RiskCategoryBreakdown(
            category = category,
            totalAppsCount = matchingApps.size,
            grantedAppsCount = grantedAppsCount,
            highestRiskLevel = highest,
            apps = matchingApps,
          )
        }
      }.sortedWith(
        compareByDescending<RiskCategoryBreakdown> { it.grantedAppsCount }
          .thenByDescending { it.category.riskWeight }
          .thenByDescending { it.totalAppsCount },
      )

      updated.copy(
        visibleApps = filteredApps,
        visibleCategories = filteredCategories,
        filteredRiskCounts = riskCounts,
      )
    }
  }
}
