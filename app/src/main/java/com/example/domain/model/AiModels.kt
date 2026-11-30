package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class AiInferenceSource(
  val label: String,
  val shortLabel: String,
) {
  ON_DEVICE_NANO(
    label = "On-Device Gemini Nano 4",
    shortLabel = "On-Device Nano 4",
  ),
  CLOUD_GEMINI(
    label = "Cloud Gemini 3.8 Flash",
    shortLabel = "Cloud Gemini",
  ),
}

enum class AiHealthGrade(val label: String) {
  OPTIMAL("Optimal"),
  GOOD("Good"),
  ATTENTION("Needs Attention"),
  CRITICAL("Critical"),
}

enum class AiRecommendationPriority(val label: String) {
  HIGH("High"),
  MEDIUM("Medium"),
  LOW("Low"),
}

enum class AiRecommendationCategory(val label: String) {
  CPU_THERMAL("CPU & Thermal"),
  MEMORY("Memory"),
  STORAGE("Storage"),
  BATTERY("Battery"),
  NETWORK("Network"),
  SECURITY("Security"),
}

enum class AiQuickActionType(val label: String) {
  BATTERY_SETTINGS("Battery Settings"),
  STORAGE_SETTINGS("Manage Storage"),
  MEMORY_SWEEP("Sweep Cache"),
  PERMISSION_AUDIT("Open Permission Audit"),
  SECURITY_SCAN("Open Security Alerts"),
  NETWORK_SETTINGS("Network Settings"),
  NONE("Done"),
}

@Immutable
data class AiRecommendation(
  val id: String,
  val title: String,
  val explanation: String,
  val expectedImpact: String,
  val priority: AiRecommendationPriority,
  val category: AiRecommendationCategory,
  val actionType: AiQuickActionType,
)

@Immutable
data class AiHealthDiagnosis(
  val headline: String,
  val summary: String,
  val healthGrade: AiHealthGrade,
  val recommendations: List<AiRecommendation>,
  val inferenceSource: AiInferenceSource,
  val modelLabel: String,
  val generatedAtMillis: Long,
)

@Immutable
data class SanitizedTelemetryContext(
  val deviceModel: String,
  val androidVersion: String,
  val cpuPercent: Float,
  val peakCoreGhz: Float?,
  val ramUsedPercent: Float,
  val ramUsedGb: Float,
  val ramTotalGb: Float,
  val storageUsedPercent: Float,
  val storageFreeGb: Float,
  val storageTotalGb: Float,
  val batteryPercent: Int,
  val batteryTempCelsius: Float?,
  val batteryStatus: String,
  val batteryHealth: String,
  val networkTransport: String,
  val networkSignalPercent: Int,
  val isNetworkMetered: Boolean,
  val criticalPermissionAppsCount: Int,
  val highPermissionAppsCount: Int,
  val totalGrantedDangerousPermissions: Int,
  val flaggedRiskSummaries: List<String>,
  val malwareCriticalCount: Int,
  val malwareWarningCount: Int,
  val rootDetected: Boolean,
  val previewLines: List<String>,
  val formattedPromptSummary: String,
)

enum class AiChatRole {
  USER,
  ASSISTANT,
}

@Immutable
data class AiChatMessage(
  val id: String,
  val role: AiChatRole,
  val text: String,
  val inferenceSource: AiInferenceSource? = null,
  val isStreaming: Boolean = false,
  val timestampMillis: Long = System.currentTimeMillis(),
)

@Immutable
data class AiStreamChunk(
  val deltaText: String,
  val inferenceSource: AiInferenceSource,
)

@Immutable
data class AiRiskExplanation(
  val appName: String,
  val riskLevelLabel: String,
  val explanation: String,
  val inferenceSource: AiInferenceSource,
  val modelLabel: String,
  val generatedAtMillis: Long,
)

@Immutable
data class CloudAiDiagnosisRecord(
  val id: String,
  val deviceId: String,
  val deviceName: String,
  val headline: String,
  val summary: String,
  val healthGrade: AiHealthGrade,
  val inferenceSource: AiInferenceSource,
  val modelLabel: String,
  val topRecommendations: List<String>,
  val cpuPercent: Float,
  val ramUsedPercent: Float,
  val storageUsedPercent: Float,
  val batteryLevel: Int,
  val createdAtMillis: Long,
)

enum class OnDeviceModelTier(val label: String) {
  NANO_4_PREVIEW("Gemini Nano 4 (Preview)"),
  NANO_4_FAST_PREVIEW("Gemini Nano 4 Fast (Preview)"),
  NANO_STABLE("Gemini Nano (Stable)"),
  NONE("Unavailable"),
}

enum class OnDeviceAvailability {
  CHECKING,
  AVAILABLE,
  DOWNLOADABLE,
  DOWNLOADING,
  UNAVAILABLE,
}

@Immutable
data class OnDeviceModelInfo(
  val availability: OnDeviceAvailability = OnDeviceAvailability.CHECKING,
  val activeTier: OnDeviceModelTier = OnDeviceModelTier.NONE,
  val isAiCoreInstalled: Boolean = false,
  val isOnline: Boolean = true,
  val modelName: String? = null,
  val statusMessage: String = "Checking on-device Gemini Nano status…",
)

sealed interface OnDeviceDownloadState {
  data class Started(val bytesToDownload: Long, val tier: OnDeviceModelTier) : OnDeviceDownloadState
  data class InProgress(
    val totalBytesDownloaded: Long,
    val bytesToDownload: Long,
    val tier: OnDeviceModelTier,
  ) : OnDeviceDownloadState
  data class Completed(val info: OnDeviceModelInfo) : OnDeviceDownloadState
  data class Failed(val message: String, val info: OnDeviceModelInfo) : OnDeviceDownloadState
}

@Immutable
data class OnDeviceTestResult(
  val success: Boolean,
  val tier: OnDeviceModelTier,
  val modelName: String,
  val latencyMs: Long,
  val responsePreview: String,
  val autoDownloaded: Boolean = false,
  val errorMessage: String? = null,
)

