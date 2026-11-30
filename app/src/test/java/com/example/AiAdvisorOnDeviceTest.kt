package com.example

import com.example.data.firebase.DiagnosisJsonParser
import com.example.domain.model.AiChatMessage
import com.example.domain.model.AiHealthDiagnosis
import com.example.domain.model.AiHealthGrade
import com.example.domain.model.AiInferenceSource
import com.example.domain.model.AiQuickActionType
import com.example.domain.model.AiRecommendation
import com.example.domain.model.AiRecommendationCategory
import com.example.domain.model.AiRecommendationPriority
import com.example.domain.model.AiRiskExplanation
import com.example.domain.model.AiStreamChunk
import com.example.domain.model.ApkInspectionResult
import com.example.domain.model.AuthUser
import com.example.domain.model.CloudAiDiagnosisRecord
import com.example.domain.model.CloudPermissionAuditRecord
import com.example.domain.model.CloudSecurityLogRecord
import com.example.domain.model.CloudTelemetryRecord
import com.example.domain.model.HealthReport
import com.example.domain.model.HealthStatus
import com.example.domain.model.MemoryBreakdown
import com.example.domain.model.NetworkDiagnostics
import com.example.domain.model.NetworkSpeed
import com.example.domain.model.OnDeviceAvailability
import com.example.domain.model.OnDeviceDownloadState
import com.example.domain.model.OnDeviceModelInfo
import com.example.domain.model.OnDeviceModelTier
import com.example.domain.model.OnDeviceTestResult
import com.example.domain.model.PermissionAuditReport
import com.example.domain.model.RamSweepResult
import com.example.domain.model.RemoteConfigPolicy
import com.example.domain.model.RootCheckResult
import com.example.domain.model.SanitizedTelemetryContext
import com.example.domain.model.SecurityLogEntry
import com.example.domain.model.SecurityLogStatus
import com.example.domain.model.SecurityReport
import com.example.domain.model.SpeedTestState
import com.example.domain.model.StorageBreakdown
import com.example.domain.model.SyncedDeviceProfile
import com.example.domain.model.SystemSnapshot
import com.example.domain.repository.AiAdvisorRepository
import com.example.domain.repository.CloudSyncRepository
import com.example.domain.repository.HealthRepository
import com.example.domain.repository.NetworkDiagnosticsRepository
import com.example.domain.repository.PermissionAuditRepository
import com.example.domain.repository.RemoteConfigRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SystemMonitorRepository
import com.example.domain.repository.UserPreferences
import com.example.domain.usecase.SanitizeTelemetryForAiUseCase
import com.example.presentation.ai.AiAdvisorEvent
import com.example.presentation.ai.AiAdvisorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AiAdvisorOnDeviceTest {

  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun diagnosisJsonParser_extractsFencedJsonAndPreservesRecommendations() {
    val rawOutput = """
      Sure, here is the assessment:
      ```json
      {
        "headline": "Cool Thermal Profile, Moderate Memory",
        "summary": "CPU is steady at 22% with 68% RAM in use and no critical security alerts.",
        "healthGrade": "GOOD",
        "recommendations": [
          {
            "title": "Sweep Cached RAM",
            "explanation": "Reclaim cached background buffers to ease memory pressure.",
            "expectedImpact": "Lower RAM pressure",
            "priority": "MEDIUM",
            "category": "MEMORY",
            "actionType": "MEMORY_SWEEP"
          }
        ]
      }
      ```
    """.trimIndent()

    val parsed = DiagnosisJsonParser.parseOrWrap(
      rawText = rawOutput,
      inferenceSource = AiInferenceSource.ON_DEVICE_NANO,
      modelLabel = "Gemini Nano 4 (Preview)",
    )

    assertEquals("Cool Thermal Profile, Moderate Memory", parsed.headline)
    assertEquals(AiHealthGrade.GOOD, parsed.healthGrade)
    assertEquals(AiInferenceSource.ON_DEVICE_NANO, parsed.inferenceSource)
    assertEquals(1, parsed.recommendations.size)
    assertEquals(AiQuickActionType.MEMORY_SWEEP, parsed.recommendations.first().actionType)
  }

  @Test
  fun diagnosisJsonParser_wrapsPlainProseFromOnDeviceModelGracefully() {
    val rawProse = "Your device thermals and battery are healthy. Consider clearing unused app caches."
    val parsed = DiagnosisJsonParser.parseOrWrap(
      rawText = rawProse,
      inferenceSource = AiInferenceSource.ON_DEVICE_NANO,
      modelLabel = "Gemini Nano 4 (Preview)",
    )

    assertEquals(AiInferenceSource.ON_DEVICE_NANO, parsed.inferenceSource)
    assertTrue(parsed.summary.contains("thermals and battery are healthy"))
    assertEquals(1, parsed.recommendations.size)
  }

  @Test
  fun testAndEnsureOnDeviceModel_whenDownloadable_downloadsThenRunsSelfTest() = runTest {
    val fakeRepo = FakeAiAdvisorRepository(
      initialInfo = OnDeviceModelInfo(
        availability = OnDeviceAvailability.DOWNLOADABLE,
        activeTier = OnDeviceModelTier.NANO_4_PREVIEW,
        isAiCoreInstalled = true,
        isOnline = true,
        statusMessage = "Gemini Nano 4 (Preview) is supported and ready to download.",
      ),
      downloadedInfo = OnDeviceModelInfo(
        availability = OnDeviceAvailability.AVAILABLE,
        activeTier = OnDeviceModelTier.NANO_4_PREVIEW,
        isAiCoreInstalled = true,
        isOnline = false,
        modelName = "nano-v4-full",
        statusMessage = "Gemini Nano 4 (Preview) (nano-v4-full) is ready offline.",
      ),
    )

    val viewModel = createViewModel(fakeRepo)
    val collectJob = launch { viewModel.uiState.collect { } }
    advanceUntilIdle()

    assertEquals(OnDeviceAvailability.DOWNLOADABLE, viewModel.uiState.value.onDeviceInfo.availability)

    viewModel.onEvent(AiAdvisorEvent.TestAndEnsureOnDeviceModel)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(1, fakeRepo.downloadCalls)
    assertEquals(1, fakeRepo.selfTestCalls)
    assertEquals(OnDeviceAvailability.AVAILABLE, state.onDeviceInfo.availability)
    assertFalse(state.isDownloadingModel)
    assertFalse(state.isTestingOnDevice)
    assertNotNull(state.onDeviceTestResult)
    assertTrue(state.onDeviceTestResult!!.success)
    assertTrue(state.onDeviceTestResult!!.autoDownloaded)
    assertTrue(state.onDeviceTestResult!!.responsePreview.contains("on-device"))

    collectJob.cancel()
  }

  @Test
  fun testAndEnsureOnDeviceModel_whenUnavailable_surfacesAuthenticReason() = runTest {
    val fakeRepo = FakeAiAdvisorRepository(
      initialInfo = OnDeviceModelInfo(
        availability = OnDeviceAvailability.UNAVAILABLE,
        activeTier = OnDeviceModelTier.NONE,
        isAiCoreInstalled = false,
        isOnline = true,
        statusMessage = "Android AICore is not installed on this device.",
      ),
    )

    val viewModel = createViewModel(fakeRepo)
    val collectJob = launch { viewModel.uiState.collect { } }
    advanceUntilIdle()

    viewModel.onEvent(AiAdvisorEvent.TestAndEnsureOnDeviceModel)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(0, fakeRepo.downloadCalls)
    assertEquals(0, fakeRepo.selfTestCalls)
    assertNotNull(state.onDeviceTestResult)
    assertFalse(state.onDeviceTestResult!!.success)
    assertEquals("Android AICore is not installed on this device.", state.onDeviceTestResult!!.errorMessage)

    collectJob.cancel()
  }

  @Test
  fun runHealthDiagnosis_whenOfflineAndAvailable_succeedsOnDeviceWithoutCloudFailure() = runTest {
    val fakeRepo = FakeAiAdvisorRepository(
      initialInfo = OnDeviceModelInfo(
        availability = OnDeviceAvailability.AVAILABLE,
        activeTier = OnDeviceModelTier.NANO_4_PREVIEW,
        isAiCoreInstalled = true,
        isOnline = false,
        modelName = "nano-v4-full",
        statusMessage = "Ready offline",
      ),
      online = false,
    )

    val viewModel = createViewModel(fakeRepo)
    val collectJob = launch { viewModel.uiState.collect { } }
    advanceUntilIdle()

    viewModel.onEvent(AiAdvisorEvent.RunHealthDiagnosis)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertNotNull(state.diagnosis)
    assertEquals(AiInferenceSource.ON_DEVICE_NANO, state.diagnosis!!.inferenceSource)
    assertFalse(state.diagnosisSavedToCloud)
    assertEquals(null, state.diagnosisError)

    collectJob.cancel()
  }

  private fun createViewModel(aiRepo: FakeAiAdvisorRepository): AiAdvisorViewModel {
    return AiAdvisorViewModel(
      aiAdvisorRepository = aiRepo,
      cloudSyncRepository = FakeCloudSyncRepository(),
      remoteConfigRepository = FakeRemoteConfigRepository(),
      systemMonitorRepository = FakeSystemMonitorRepository(),
      healthRepository = FakeHealthRepository(),
      networkDiagnosticsRepository = FakeNetworkDiagnosticsRepository(),
      permissionAuditRepository = FakePermissionAuditRepository(),
      securityRepository = FakeSecurityRepository(),
      sanitizeTelemetryForAiUseCase = SanitizeTelemetryForAiUseCase(),
    )
  }

  private class FakeAiAdvisorRepository(
    initialInfo: OnDeviceModelInfo,
    private val downloadedInfo: OnDeviceModelInfo = initialInfo,
    private val online: Boolean = initialInfo.isOnline,
  ) : AiAdvisorRepository {

    private var currentInfo: OnDeviceModelInfo = initialInfo
    var downloadCalls = 0
    var selfTestCalls = 0

    override fun isAiCoreInstalled(): Boolean = currentInfo.isAiCoreInstalled

    override fun isDeviceOnline(): Boolean = online

    override suspend fun checkOnDeviceModelStatus(): OnDeviceModelInfo = currentInfo

    override fun downloadOnDeviceModel(): Flow<OnDeviceDownloadState> = flow {
      downloadCalls++
      emit(OnDeviceDownloadState.Started(bytesToDownload = 10_000_000L, tier = currentInfo.activeTier))
      emit(
        OnDeviceDownloadState.InProgress(
          totalBytesDownloaded = 5_000_000L,
          bytesToDownload = 10_000_000L,
          tier = currentInfo.activeTier,
        ),
      )
      currentInfo = downloadedInfo
      emit(OnDeviceDownloadState.Completed(downloadedInfo))
    }

    override suspend fun runOnDeviceSelfTest(): OnDeviceTestResult {
      selfTestCalls++
      return OnDeviceTestResult(
        success = true,
        tier = currentInfo.activeTier,
        modelName = currentInfo.modelName ?: "nano-v4-full",
        latencyMs = 142L,
        responsePreview = "DroidPulse on-device Gemini Nano 4 is active offline.",
      )
    }

    override suspend fun analyzeDeviceHealth(
      telemetryContext: SanitizedTelemetryContext,
      preferOnDevice: Boolean,
    ): Result<AiHealthDiagnosis> = Result.success(
      AiHealthDiagnosis(
        headline = "Offline Telemetry Looks Healthy",
        summary = "Analyzed locally via on-device Gemini Nano 4.",
        healthGrade = AiHealthGrade.OPTIMAL,
        recommendations = listOf(
          AiRecommendation(
            id = "rec_1",
            title = "Keep Background Sync Balanced",
            explanation = "CPU and battery temperature are within safe bounds.",
            expectedImpact = "Sustained battery life",
            priority = AiRecommendationPriority.LOW,
            category = AiRecommendationCategory.BATTERY,
            actionType = AiQuickActionType.NONE,
          ),
        ),
        inferenceSource = AiInferenceSource.ON_DEVICE_NANO,
        modelLabel = "Gemini Nano 4 (Preview)",
        generatedAtMillis = System.currentTimeMillis(),
      ),
    )

    override suspend fun explainAppRisk(
      appName: String,
      riskLevelLabel: String,
      riskScore: Int,
      isSideloaded: Boolean,
      categories: List<String>,
      grantedPermissions: List<String>,
      reasonSummary: String,
      preferOnDevice: Boolean,
    ): Result<AiRiskExplanation> = Result.success(
      AiRiskExplanation(
        appName = appName,
        riskLevelLabel = riskLevelLabel,
        explanation = "Offline explanation ready.",
        inferenceSource = AiInferenceSource.ON_DEVICE_NANO,
        modelLabel = "Gemini Nano 4 (Preview)",
        generatedAtMillis = System.currentTimeMillis(),
      ),
    )

    override fun streamCoachReply(
      telemetryContext: SanitizedTelemetryContext,
      history: List<AiChatMessage>,
      userMessage: String,
      preferOnDevice: Boolean,
    ): Flow<AiStreamChunk> = flowOf(
      AiStreamChunk("Local Nano reply.", AiInferenceSource.ON_DEVICE_NANO),
    )
  }

  private class FakeCloudSyncRepository : CloudSyncRepository {
    override fun getCurrentDeviceId(): String = "dev_test"
    override fun observeDevices(userId: String): Flow<List<SyncedDeviceProfile>> = emptyFlow()
    override fun observePermissionAudits(userId: String): Flow<List<CloudPermissionAuditRecord>> = emptyFlow()
    override fun observeSecurityLogs(userId: String): Flow<List<CloudSecurityLogRecord>> = emptyFlow()
    override fun observeTelemetrySnapshots(userId: String): Flow<List<CloudTelemetryRecord>> = emptyFlow()
    override fun observeAiDiagnoses(userId: String): Flow<List<CloudAiDiagnosisRecord>> = flowOf(emptyList())
    override fun observeSyncedPreferences(userId: String): Flow<UserPreferences?> = flowOf(null)
    override suspend fun upsertUserProfile(user: AuthUser): Result<Unit> = Result.success(Unit)
    override suspend fun syncPreferences(preferences: UserPreferences): Result<Unit> = Result.success(Unit)
    override suspend fun upsertCurrentDevice(snapshot: SystemSnapshot): Result<Unit> = Result.success(Unit)
    override suspend fun uploadPermissionAudit(report: PermissionAuditReport): Result<Unit> = Result.success(Unit)
    override suspend fun uploadSecurityLog(
      title: String,
      detail: String,
      status: SecurityLogStatus,
      packageTag: String?,
      threatsFound: Int,
      packagesScanned: Int,
    ): Result<Unit> = Result.success(Unit)
    override suspend fun uploadTelemetrySnapshot(snapshot: SystemSnapshot): Result<Unit> = Result.success(Unit)
    override suspend fun uploadAiDiagnosis(
      diagnosis: AiHealthDiagnosis,
      telemetryContext: SanitizedTelemetryContext,
    ): Result<Unit> = Result.failure(IllegalStateException("Offline"))
    override suspend fun deletePermissionAudit(auditId: String): Result<Unit> = Result.success(Unit)
    override suspend fun deleteSecurityLog(logId: String): Result<Unit> = Result.success(Unit)
    override suspend fun deleteAiDiagnosis(diagnosisId: String): Result<Unit> = Result.success(Unit)
  }

  private class FakeRemoteConfigRepository : RemoteConfigRepository {
    override val policyFlow: StateFlow<RemoteConfigPolicy> = MutableStateFlow(RemoteConfigPolicy())
    override suspend fun fetchAndActivate(forceRefresh: Boolean): Result<RemoteConfigPolicy> =
      Result.success(policyFlow.value)
  }

  private class FakeSystemMonitorRepository : SystemMonitorRepository {
    private val snapshot = SystemSnapshot(
      timestampMillis = 1_700_000_000_000L,
      cpuPercent = 18.0f,
      cpuSource = "/proc/stat",
      coreFrequencies = emptyList(),
      memory = MemoryBreakdown(
        totalBytes = 8_000_000_000L,
        availableBytes = 4_000_000_000L,
        cachedBytes = 1_000_000_000L,
        swapTotalBytes = 2_000_000_000L,
        swapFreeBytes = 1_500_000_000L,
        sourceLabel = "/proc/meminfo",
      ),
      storage = StorageBreakdown(
        totalBytes = 128_000_000_000L,
        availableBytes = 64_000_000_000L,
        usedBytes = 64_000_000_000L,
      ),
      network = NetworkSpeed(0.0, 0.0, 0L, 0L),
      batteryTempCelsius = 30.0f,
      batteryPercent = 85,
      healthStatus = HealthStatus.OPTIMAL,
    )

    override fun observeLiveSnapshots(intervalMillis: Long): Flow<SystemSnapshot> = flowOf(snapshot)
    override suspend fun getCachedSnapshot(): SystemSnapshot = snapshot
    override suspend fun collectSingleSnapshot(): SystemSnapshot = snapshot
    override suspend fun persistSnapshot(snapshot: SystemSnapshot) {}
    override fun observeHistorySince(sinceMillis: Long): Flow<List<SystemSnapshot>> = flowOf(emptyList())
    override suspend fun pruneHistoryOlderThan(cutoffMillis: Long) {}
    override suspend fun performCacheSweep(): RamSweepResult =
      RamSweepResult(1024L, 1, System.currentTimeMillis(), "Cleared")
  }

  private class FakeHealthRepository : HealthRepository {
    private val report = HealthReport(
      batteryHealthLabel = "Good",
      batteryStatusLabel = "Discharging",
      batteryPercent = 85,
      batteryTempCelsius = 30.0f,
      batteryVoltageMv = 4100,
      thermalZones = emptyList(),
      usingThermalFallback = false,
      rootCheck = RootCheckResult(false, false, "green", false, emptyList()),
      uptimeMillis = 100_000L,
      isIgnoringBatteryOptimizations = false,
      deviceManufacturer = "Google",
      deviceModel = "Pixel 9",
      androidVersion = "16",
    )
    override fun observeHealthReport(intervalMillis: Long): Flow<HealthReport> = flowOf(report)
    override suspend fun getHealthReportSnapshot(): HealthReport = report
  }

  private class FakeNetworkDiagnosticsRepository : NetworkDiagnosticsRepository {
    override fun observeNetworkDiagnostics(intervalMillis: Long): Flow<NetworkDiagnostics> =
      flowOf(NetworkDiagnostics(isConnected = false))
    override fun runSpeedTest(): Flow<SpeedTestState> = emptyFlow()
  }

  private class FakePermissionAuditRepository : PermissionAuditRepository {
    override suspend fun auditInstalledApps(includeSystemApps: Boolean): PermissionAuditReport =
      PermissionAuditReport(
        scannedAtMillis = System.currentTimeMillis(),
        totalInstalledApps = 10,
        appsWithDangerousPermissions = 1,
        totalGrantedDangerousPermissions = 1,
        criticalRiskCount = 0,
        highRiskCount = 0,
        moderateRiskCount = 1,
        lowRiskCount = 0,
        auditedApps = emptyList(),
        categoryBreakdowns = emptyList(),
      )
  }

  private class FakeSecurityRepository : SecurityRepository {
    override suspend fun scanInstalledPackages(): SecurityReport =
      SecurityReport(
        scannedAtMillis = System.currentTimeMillis(),
        totalPackagesScanned = 10,
        criticalCount = 0,
        warningCount = 0,
        infoCount = 0,
        flaggedApps = emptyList(),
        permissionGroups = emptyList(),
      )
    override suspend fun inspectApkUri(uriString: String): ApkInspectionResult =
      error("Unused")
    override suspend fun getThreatDbCount(): Int = 0
    override fun observeSecurityLogs(): Flow<List<SecurityLogEntry>> = flowOf(emptyList())
    override suspend fun clearSecurityLogs() {}
  }
}
