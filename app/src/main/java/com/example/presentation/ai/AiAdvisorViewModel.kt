package com.example.presentation.ai

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreError
import com.example.domain.model.AiChatMessage
import com.example.domain.model.AiChatRole
import com.example.domain.model.AiHealthDiagnosis
import com.example.domain.model.AiQuickActionType
import com.example.domain.model.CloudAiDiagnosisRecord
import com.example.domain.model.OnDeviceAvailability
import com.example.domain.model.OnDeviceDownloadState
import com.example.domain.model.OnDeviceModelInfo
import com.example.domain.model.OnDeviceTestResult
import com.example.domain.model.SanitizedTelemetryContext
import com.example.domain.repository.AiAdvisorRepository
import com.example.domain.repository.CloudSyncRepository
import com.example.domain.repository.HealthRepository
import com.example.domain.repository.NetworkDiagnosticsRepository
import com.example.domain.repository.PermissionAuditRepository
import com.example.domain.repository.RemoteConfigRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SystemMonitorRepository
import com.example.domain.usecase.SanitizeTelemetryForAiUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AiAdvisorTab {
  DIAGNOSIS,
  COACH,
  HISTORY,
}

@Immutable
data class AiAdvisorUiState(
  val selectedTab: AiAdvisorTab = AiAdvisorTab.DIAGNOSIS,
  val sanitizedContext: SanitizedTelemetryContext? = null,
  val isLoadingContext: Boolean = true,
  val isPreviewExpanded: Boolean = false,
  val isAiCoreInstalled: Boolean = false,
  val onDeviceInfo: OnDeviceModelInfo = OnDeviceModelInfo(),
  val isTestingOnDevice: Boolean = false,
  val isDownloadingModel: Boolean = false,
  val downloadBytesTotal: Long = 0L,
  val downloadBytesCompleted: Long = 0L,
  val onDeviceTestResult: OnDeviceTestResult? = null,
  val featureEnabled: Boolean = true,
  val preferOnDevicePolicy: Boolean = true,
  val saveToCloudEnabled: Boolean = true,
  val isAnalyzing: Boolean = false,
  val diagnosis: AiHealthDiagnosis? = null,
  val diagnosisSavedToCloud: Boolean = false,
  val isSavingDiagnosis: Boolean = false,
  val diagnosisError: String? = null,
  val chatMessages: List<AiChatMessage> = emptyList(),
  val chatInput: String = "",
  val isStreamingChat: Boolean = false,
  val chatError: String? = null,
  val savedDiagnoses: List<CloudAiDiagnosisRecord> = emptyList(),
  val historyError: String? = null,
)

sealed interface AiAdvisorEvent {
  data class SelectTab(val tab: AiAdvisorTab) : AiAdvisorEvent
  data object TogglePreviewExpanded : AiAdvisorEvent
  data class ToggleSaveToCloud(val enabled: Boolean) : AiAdvisorEvent
  data object RefreshTelemetryContext : AiAdvisorEvent
  data object RefreshOnDeviceStatus : AiAdvisorEvent
  data object TestAndEnsureOnDeviceModel : AiAdvisorEvent
  data object DownloadOnDeviceModel : AiAdvisorEvent
  data object RunHealthDiagnosis : AiAdvisorEvent
  data object SaveCurrentDiagnosis : AiAdvisorEvent
  data class ExecuteQuickAction(val actionType: AiQuickActionType) : AiAdvisorEvent
  data class UpdateChatInput(val input: String) : AiAdvisorEvent
  data class SendChatPrompt(val prompt: String? = null) : AiAdvisorEvent
  data object ClearChat : AiAdvisorEvent
  data class DeleteSavedDiagnosis(val diagnosisId: String) : AiAdvisorEvent
  data object DismissErrors : AiAdvisorEvent
}

sealed interface AiAdvisorEffect {
  data class ShowMessage(val message: String) : AiAdvisorEffect
  data object OpenBatterySettings : AiAdvisorEffect
  data object OpenStorageSettings : AiAdvisorEffect
  data object OpenNetworkSettings : AiAdvisorEffect
  data object NavigateToPermissionAudit : AiAdvisorEffect
  data object NavigateToSecurityAlerts : AiAdvisorEffect
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AiAdvisorViewModel @Inject constructor(
  private val aiAdvisorRepository: AiAdvisorRepository,
  private val cloudSyncRepository: CloudSyncRepository,
  private val remoteConfigRepository: RemoteConfigRepository,
  private val systemMonitorRepository: SystemMonitorRepository,
  private val healthRepository: HealthRepository,
  private val networkDiagnosticsRepository: NetworkDiagnosticsRepository,
  private val permissionAuditRepository: PermissionAuditRepository,
  private val securityRepository: SecurityRepository,
  private val sanitizeTelemetryForAiUseCase: SanitizeTelemetryForAiUseCase,
) : ViewModel() {

  private val activeUserId = MutableStateFlow<String?>(null)
  private val internalState = MutableStateFlow(
    AiAdvisorUiState(
      isAiCoreInstalled = aiAdvisorRepository.isAiCoreInstalled(),
      onDeviceInfo = OnDeviceModelInfo(
        isAiCoreInstalled = aiAdvisorRepository.isAiCoreInstalled(),
        isOnline = aiAdvisorRepository.isDeviceOnline(),
      ),
    ),
  )
  private val historyErrorFlow = MutableStateFlow<String?>(null)

  private val _effects = Channel<AiAdvisorEffect>(Channel.BUFFERED)
  val effects: Flow<AiAdvisorEffect> = _effects.receiveAsFlow()

  private var chatStreamJob: Job? = null
  private var onDeviceJob: Job? = null

  private val savedDiagnosesFlow: Flow<List<CloudAiDiagnosisRecord>> = activeUserId.flatMapLatest { uid ->
    if (uid.isNullOrBlank()) {
      flowOf(emptyList())
    } else {
      cloudSyncRepository.observeAiDiagnoses(uid)
        .catch { err ->
          val firestoreErr = unwrapFirestoreError(err)
          if (firestoreErr == null && err is CancellationException) throw err
          historyErrorFlow.update {
            firestoreErr?.localizedMessage ?: err.localizedMessage ?: "Saved AI history temporarily unavailable."
          }
          emit(emptyList())
        }
        .onStart { emit(emptyList()) }
    }
  }

  val uiState: StateFlow<AiAdvisorUiState> = combine(
    internalState,
    remoteConfigRepository.policyFlow,
    savedDiagnosesFlow,
    historyErrorFlow,
  ) { state, policy, saved, histErr ->
    state.copy(
      featureEnabled = policy.featureAiAdvisorEnabled,
      preferOnDevicePolicy = policy.aiPreferOnDeviceEnabled,
      savedDiagnoses = saved,
      historyError = histErr,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000L),
    initialValue = AiAdvisorUiState(
      isAiCoreInstalled = aiAdvisorRepository.isAiCoreInstalled(),
      onDeviceInfo = OnDeviceModelInfo(
        isAiCoreInstalled = aiAdvisorRepository.isAiCoreInstalled(),
        isOnline = aiAdvisorRepository.isDeviceOnline(),
      ),
    ),
  )

  init {
    refreshTelemetryContext()
    refreshOnDeviceStatus()
  }

  fun bindUser(userId: String) {
    if (activeUserId.value != userId) {
      historyErrorFlow.update { null }
      activeUserId.value = userId
    }
  }

  fun onEvent(event: AiAdvisorEvent) {
    when (event) {
      is AiAdvisorEvent.SelectTab -> internalState.update { it.copy(selectedTab = event.tab) }
      AiAdvisorEvent.TogglePreviewExpanded -> internalState.update { it.copy(isPreviewExpanded = !it.isPreviewExpanded) }
      is AiAdvisorEvent.ToggleSaveToCloud -> internalState.update { it.copy(saveToCloudEnabled = event.enabled) }
      AiAdvisorEvent.RefreshTelemetryContext -> refreshTelemetryContext()
      AiAdvisorEvent.RefreshOnDeviceStatus -> refreshOnDeviceStatus()
      AiAdvisorEvent.TestAndEnsureOnDeviceModel -> testAndEnsureOnDeviceModel()
      AiAdvisorEvent.DownloadOnDeviceModel -> startDownloadOnly()
      AiAdvisorEvent.RunHealthDiagnosis -> runHealthDiagnosis()
      AiAdvisorEvent.SaveCurrentDiagnosis -> saveCurrentDiagnosisToCloud()
      is AiAdvisorEvent.ExecuteQuickAction -> handleQuickAction(event.actionType)
      is AiAdvisorEvent.UpdateChatInput -> internalState.update { it.copy(chatInput = event.input) }
      is AiAdvisorEvent.SendChatPrompt -> sendChatMessage(event.prompt)
      AiAdvisorEvent.ClearChat -> {
        chatStreamJob?.cancel()
        internalState.update {
          it.copy(chatMessages = emptyList(), isStreamingChat = false, chatError = null)
        }
      }
      is AiAdvisorEvent.DeleteSavedDiagnosis -> deleteSavedDiagnosis(event.diagnosisId)
      AiAdvisorEvent.DismissErrors -> {
        historyErrorFlow.update { null }
        internalState.update { it.copy(diagnosisError = null, chatError = null) }
      }
    }
  }

  private fun refreshOnDeviceStatus() {
    viewModelScope.launch {
      internalState.update {
        it.copy(
          onDeviceInfo = it.onDeviceInfo.copy(
            availability = OnDeviceAvailability.CHECKING,
            isAiCoreInstalled = aiAdvisorRepository.isAiCoreInstalled(),
            isOnline = aiAdvisorRepository.isDeviceOnline(),
            statusMessage = "Checking on-device Gemini Nano 4 status…",
          ),
        )
      }
      try {
        val info = aiAdvisorRepository.checkOnDeviceModelStatus()
        internalState.update {
          it.copy(
            isAiCoreInstalled = info.isAiCoreInstalled,
            onDeviceInfo = info,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        internalState.update {
          it.copy(
            onDeviceInfo = OnDeviceModelInfo(
              availability = OnDeviceAvailability.UNAVAILABLE,
              isAiCoreInstalled = aiAdvisorRepository.isAiCoreInstalled(),
              isOnline = aiAdvisorRepository.isDeviceOnline(),
              statusMessage = e.localizedMessage ?: "Unable to query on-device Gemini Nano status.",
            ),
          )
        }
      }
    }
  }

  private fun testAndEnsureOnDeviceModel() {
    if (internalState.value.isTestingOnDevice || internalState.value.isDownloadingModel) return
    onDeviceJob?.cancel()
    onDeviceJob = viewModelScope.launch {
      internalState.update {
        it.copy(
          isTestingOnDevice = true,
          onDeviceTestResult = null,
          onDeviceInfo = it.onDeviceInfo.copy(
            availability = OnDeviceAvailability.CHECKING,
            statusMessage = "Checking on-device Gemini Nano 4 readiness…",
          ),
        )
      }
      try {
        val initialInfo = aiAdvisorRepository.checkOnDeviceModelStatus()
        internalState.update {
          it.copy(
            isAiCoreInstalled = initialInfo.isAiCoreInstalled,
            onDeviceInfo = initialInfo,
          )
        }

        when (initialInfo.availability) {
          OnDeviceAvailability.AVAILABLE -> {
            val result = aiAdvisorRepository.runOnDeviceSelfTest()
            internalState.update {
              it.copy(
                isTestingOnDevice = false,
                onDeviceTestResult = result,
              )
            }
          }

          OnDeviceAvailability.DOWNLOADABLE, OnDeviceAvailability.DOWNLOADING -> {
            val downloadedOk = performModelDownload(initialInfo)
            if (downloadedOk) {
              val result = aiAdvisorRepository.runOnDeviceSelfTest().copy(autoDownloaded = true)
              internalState.update {
                it.copy(
                  isTestingOnDevice = false,
                  isDownloadingModel = false,
                  onDeviceTestResult = result,
                )
              }
            } else {
              val latest = internalState.value.onDeviceInfo
              internalState.update {
                it.copy(
                  isTestingOnDevice = false,
                  isDownloadingModel = false,
                  onDeviceTestResult = OnDeviceTestResult(
                    success = false,
                    tier = latest.activeTier,
                    modelName = latest.modelName ?: latest.activeTier.label,
                    latencyMs = 0L,
                    responsePreview = "",
                    autoDownloaded = false,
                    errorMessage = latest.statusMessage,
                  ),
                )
              }
            }
          }

          OnDeviceAvailability.UNAVAILABLE, OnDeviceAvailability.CHECKING -> {
            internalState.update {
              it.copy(
                isTestingOnDevice = false,
                onDeviceTestResult = OnDeviceTestResult(
                  success = false,
                  tier = initialInfo.activeTier,
                  modelName = initialInfo.modelName ?: initialInfo.activeTier.label,
                  latencyMs = 0L,
                  responsePreview = "",
                  errorMessage = initialInfo.statusMessage,
                ),
              )
            }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        internalState.update {
          it.copy(
            isTestingOnDevice = false,
            isDownloadingModel = false,
            onDeviceTestResult = OnDeviceTestResult(
              success = false,
              tier = it.onDeviceInfo.activeTier,
              modelName = it.onDeviceInfo.modelName ?: "Gemini Nano",
              latencyMs = 0L,
              responsePreview = "",
              errorMessage = e.localizedMessage ?: "On-device AI test failed.",
            ),
          )
        }
      }
    }
  }

  private fun startDownloadOnly() {
    if (internalState.value.isDownloadingModel || internalState.value.isTestingOnDevice) return
    onDeviceJob?.cancel()
    onDeviceJob = viewModelScope.launch {
      try {
        val currentInfo = aiAdvisorRepository.checkOnDeviceModelStatus()
        val ok = performModelDownload(currentInfo)
        if (ok) {
          _effects.send(AiAdvisorEffect.ShowMessage("On-device Gemini Nano model downloaded and ready offline."))
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        internalState.update {
          it.copy(
            isDownloadingModel = false,
            onDeviceInfo = it.onDeviceInfo.copy(
              statusMessage = e.localizedMessage ?: "Model download failed.",
            ),
          )
        }
      }
    }
  }

  private suspend fun performModelDownload(initialInfo: OnDeviceModelInfo): Boolean {
    internalState.update {
      it.copy(
        isDownloadingModel = true,
        downloadBytesTotal = 0L,
        downloadBytesCompleted = 0L,
        onDeviceInfo = initialInfo.copy(
          availability = OnDeviceAvailability.DOWNLOADING,
          statusMessage = "Downloading ${initialInfo.activeTier.label} for offline on-device AI…",
        ),
      )
    }

    var completedSuccess = false
    aiAdvisorRepository.downloadOnDeviceModel().collect { progress ->
      when (progress) {
        is OnDeviceDownloadState.Started -> {
          internalState.update {
            it.copy(
              isDownloadingModel = true,
              downloadBytesTotal = progress.bytesToDownload,
              downloadBytesCompleted = 0L,
              onDeviceInfo = it.onDeviceInfo.copy(
                availability = OnDeviceAvailability.DOWNLOADING,
                activeTier = progress.tier,
                statusMessage = "Downloading ${progress.tier.label}…",
              ),
            )
          }
        }
        is OnDeviceDownloadState.InProgress -> {
          internalState.update {
            it.copy(
              isDownloadingModel = true,
              downloadBytesTotal = progress.bytesToDownload,
              downloadBytesCompleted = progress.totalBytesDownloaded,
              onDeviceInfo = it.onDeviceInfo.copy(
                availability = OnDeviceAvailability.DOWNLOADING,
                activeTier = progress.tier,
              ),
            )
          }
        }
        is OnDeviceDownloadState.Completed -> {
          completedSuccess = true
          internalState.update {
            it.copy(
              isDownloadingModel = false,
              isAiCoreInstalled = progress.info.isAiCoreInstalled,
              onDeviceInfo = progress.info,
            )
          }
        }
        is OnDeviceDownloadState.Failed -> {
          completedSuccess = false
          internalState.update {
            it.copy(
              isDownloadingModel = false,
              isAiCoreInstalled = progress.info.isAiCoreInstalled,
              onDeviceInfo = progress.info.copy(
                statusMessage = progress.message,
              ),
            )
          }
        }
      }
    }
    return completedSuccess
  }

  private fun refreshTelemetryContext() {
    viewModelScope.launch {
      internalState.update { it.copy(isLoadingContext = true) }
      try {
        val snapshot = systemMonitorRepository.collectSingleSnapshot()
        val health = runCatching { healthRepository.getHealthReportSnapshot() }.getOrNull()
        val network = runCatching { networkDiagnosticsRepository.observeNetworkDiagnostics(2500L).first() }.getOrNull()
        val audit = runCatching { permissionAuditRepository.auditInstalledApps(includeSystemApps = false) }.getOrNull()
        val security = runCatching { securityRepository.scanInstalledPackages() }.getOrNull()

        val sanitized = sanitizeTelemetryForAiUseCase(
          snapshot = snapshot,
          healthReport = health,
          network = network,
          permissionAudit = audit,
          securityReport = security,
        )
        internalState.update {
          it.copy(
            sanitizedContext = sanitized,
            isLoadingContext = false,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        internalState.update {
          it.copy(
            isLoadingContext = false,
            diagnosisError = e.localizedMessage ?: "Unable to collect live device telemetry.",
          )
        }
      }
    }
  }

  private fun runHealthDiagnosis() {
    val current = uiState.value
    if (!current.featureEnabled || current.isAnalyzing) return

    viewModelScope.launch {
      internalState.update {
        it.copy(
          isAnalyzing = true,
          diagnosisError = null,
          diagnosisSavedToCloud = false,
        )
      }
      try {
        val snapshot = systemMonitorRepository.collectSingleSnapshot()
        val health = runCatching { healthRepository.getHealthReportSnapshot() }.getOrNull()
        val network = runCatching { networkDiagnosticsRepository.observeNetworkDiagnostics(2500L).first() }.getOrNull()
        val audit = runCatching { permissionAuditRepository.auditInstalledApps(includeSystemApps = false) }.getOrNull()
        val security = runCatching { securityRepository.scanInstalledPackages() }.getOrNull()

        val sanitized = sanitizeTelemetryForAiUseCase(
          snapshot = snapshot,
          healthReport = health,
          network = network,
          permissionAudit = audit,
          securityReport = security,
        )
        internalState.update { it.copy(sanitizedContext = sanitized, isLoadingContext = false) }

        val result = aiAdvisorRepository.analyzeDeviceHealth(
          telemetryContext = sanitized,
          preferOnDevice = uiState.value.preferOnDevicePolicy,
        )

        result.onSuccess { diagnosis ->
          internalState.update {
            it.copy(
              isAnalyzing = false,
              diagnosis = diagnosis,
              diagnosisError = null,
            )
          }
          if (internalState.value.saveToCloudEnabled) {
            if (aiAdvisorRepository.isDeviceOnline()) {
              uploadDiagnosisReport(diagnosis, sanitized, silentSuccess = false)
            } else {
              _effects.send(
                AiAdvisorEffect.ShowMessage("Offline on-device diagnosis complete. Tap Save to Cloud once back online."),
              )
            }
          }
        }.onFailure { err ->
          internalState.update {
            it.copy(
              isAnalyzing = false,
              diagnosisError = err.localizedMessage ?: "AI health diagnosis failed.",
            )
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        internalState.update {
          it.copy(
            isAnalyzing = false,
            diagnosisError = e.localizedMessage ?: "Unable to complete AI health diagnosis.",
          )
        }
      }
    }
  }

  private fun saveCurrentDiagnosisToCloud() {
    val state = internalState.value
    val diagnosis = state.diagnosis ?: return
    val sanitized = state.sanitizedContext ?: return
    if (state.isSavingDiagnosis || state.diagnosisSavedToCloud) return

    viewModelScope.launch {
      uploadDiagnosisReport(diagnosis, sanitized, silentSuccess = false)
    }
  }

  private suspend fun uploadDiagnosisReport(
    diagnosis: AiHealthDiagnosis,
    sanitized: SanitizedTelemetryContext,
    silentSuccess: Boolean,
  ) {
    internalState.update { it.copy(isSavingDiagnosis = true) }
    val uploadResult = cloudSyncRepository.uploadAiDiagnosis(diagnosis, sanitized)
    uploadResult.onSuccess {
      internalState.update { it.copy(isSavingDiagnosis = false, diagnosisSavedToCloud = true) }
      if (!silentSuccess) {
        _effects.send(AiAdvisorEffect.ShowMessage("AI diagnosis saved to Cloud Firestore history."))
      }
    }.onFailure { err ->
      internalState.update { it.copy(isSavingDiagnosis = false) }
      _effects.send(
        AiAdvisorEffect.ShowMessage(
          err.localizedMessage ?: "Diagnosis generated, but cloud archive failed.",
        ),
      )
    }
  }

  private fun sendChatMessage(overridePrompt: String?) {
    val state = uiState.value
    if (!state.featureEnabled || state.isStreamingChat) return

    val messageText = (overridePrompt ?: state.chatInput).trim()
    if (messageText.isEmpty()) return

    val userMsg = AiChatMessage(
      id = "user_${UUID.randomUUID()}",
      role = AiChatRole.USER,
      text = messageText,
    )
    val assistantId = "ai_${UUID.randomUUID()}"
    val placeholderAssistant = AiChatMessage(
      id = assistantId,
      role = AiChatRole.ASSISTANT,
      text = "",
      isStreaming = true,
    )

    val historyBeforeSend = state.chatMessages
    internalState.update {
      it.copy(
        chatInput = if (overridePrompt == null) "" else it.chatInput,
        chatMessages = it.chatMessages + userMsg + placeholderAssistant,
        isStreamingChat = true,
        chatError = null,
      )
    }

    chatStreamJob?.cancel()
    chatStreamJob = viewModelScope.launch {
      try {
        val context = internalState.value.sanitizedContext ?: run {
          val snap = systemMonitorRepository.collectSingleSnapshot()
          val health = runCatching { healthRepository.getHealthReportSnapshot() }.getOrNull()
          val net = runCatching { networkDiagnosticsRepository.observeNetworkDiagnostics(2500L).first() }.getOrNull()
          sanitizeTelemetryForAiUseCase(snap, health, net, null, null).also { fresh ->
            internalState.update { st -> st.copy(sanitizedContext = fresh, isLoadingContext = false) }
          }
        }

        val buffer = StringBuilder()
        aiAdvisorRepository.streamCoachReply(
          telemetryContext = context,
          history = historyBeforeSend,
          userMessage = messageText,
          preferOnDevice = uiState.value.preferOnDevicePolicy,
        ).collect { chunk ->
          buffer.append(chunk.deltaText)
          val updatedText = buffer.toString()
          internalState.update { current ->
            current.copy(
              chatMessages = current.chatMessages.map { msg ->
                if (msg.id == assistantId) {
                  msg.copy(
                    text = updatedText,
                    inferenceSource = chunk.inferenceSource,
                    isStreaming = true,
                  )
                } else {
                  msg
                }
              },
            )
          }
        }

        internalState.update { current ->
          val finalText = buffer.toString().trim()
          current.copy(
            isStreamingChat = false,
            chatMessages = current.chatMessages.mapNotNull { msg ->
              if (msg.id == assistantId) {
                if (finalText.isBlank()) null else msg.copy(text = finalText, isStreaming = false)
              } else {
                msg
              }
            },
            chatError = if (finalText.isBlank()) "AI Coach returned an empty reply. Please retry." else null,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        internalState.update { current ->
          current.copy(
            isStreamingChat = false,
            chatMessages = current.chatMessages.filterNot { it.id == assistantId && it.text.isBlank() }
              .map { if (it.id == assistantId) it.copy(isStreaming = false) else it },
            chatError = e.localizedMessage ?: "Unable to reach AI Coach.",
          )
        }
      }
    }
  }

  private fun handleQuickAction(actionType: AiQuickActionType) {
    viewModelScope.launch {
      when (actionType) {
        AiQuickActionType.BATTERY_SETTINGS -> _effects.send(AiAdvisorEffect.OpenBatterySettings)
        AiQuickActionType.STORAGE_SETTINGS -> _effects.send(AiAdvisorEffect.OpenStorageSettings)
        AiQuickActionType.NETWORK_SETTINGS -> _effects.send(AiAdvisorEffect.OpenNetworkSettings)
        AiQuickActionType.PERMISSION_AUDIT -> _effects.send(AiAdvisorEffect.NavigateToPermissionAudit)
        AiQuickActionType.SECURITY_SCAN -> _effects.send(AiAdvisorEffect.NavigateToSecurityAlerts)
        AiQuickActionType.MEMORY_SWEEP -> {
          val sweep = runCatching { systemMonitorRepository.performCacheSweep() }.getOrNull()
          val msg = sweep?.summaryMessage ?: "App cache sweep complete."
          _effects.send(AiAdvisorEffect.ShowMessage(msg))
          refreshTelemetryContext()
        }
        AiQuickActionType.NONE -> Unit
      }
    }
  }

  private fun deleteSavedDiagnosis(diagnosisId: String) {
    viewModelScope.launch {
      cloudSyncRepository.deleteAiDiagnosis(diagnosisId)
        .onSuccess { _effects.send(AiAdvisorEffect.ShowMessage("Deleted saved AI diagnosis.")) }
        .onFailure { err ->
          historyErrorFlow.update { err.localizedMessage ?: "Unable to delete AI diagnosis." }
        }
    }
  }
}
