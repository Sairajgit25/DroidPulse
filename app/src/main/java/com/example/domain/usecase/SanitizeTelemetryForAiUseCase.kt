package com.example.domain.usecase

import com.example.domain.model.AccessRiskLevel
import com.example.domain.model.HealthReport
import com.example.domain.model.NetworkDiagnostics
import com.example.domain.model.PermissionAuditReport
import com.example.domain.model.SanitizedTelemetryContext
import com.example.domain.model.SecurityReport
import com.example.domain.model.SystemSnapshot
import java.util.Locale
import javax.inject.Inject

/**
 * Pure-Kotlin privacy boundary that prepares sanitized hardware telemetry and flagged risk
 * summaries before any AI prompt is built.
 *
 * Strictly excluded:
 * - User IDs, Google account names, and email addresses
 * - Wi-Fi SSIDs, carrier identifiers, local IP addresses, and gateway addresses
 * - Full installed package inventories (only top flagged risk summaries are included)
 * - File paths or raw Android identifiers
 */
class SanitizeTelemetryForAiUseCase @Inject constructor() {

  operator fun invoke(
    snapshot: SystemSnapshot,
    healthReport: HealthReport?,
    network: NetworkDiagnostics?,
    permissionAudit: PermissionAuditReport?,
    securityReport: SecurityReport?,
  ): SanitizedTelemetryContext {
    val maker = sanitizeText(healthReport?.deviceManufacturer ?: "Android", maxLen = 32)
    val model = sanitizeText(healthReport?.deviceModel ?: "Device", maxLen = 48)
    val deviceModel = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
    val androidVersion = sanitizeText(healthReport?.androidVersion ?: "Android", maxLen = 20)

    val cpuPercent = (snapshot.cpuPercent ?: estimateCpuFromCores(snapshot)).coerceIn(0f, 100f)
    val peakCoreGhz = snapshot.coreFrequencies
      .maxOfOrNull { it.currentKhz / 1_000_000f }
      ?.takeIf { it > 0f }

    val bytesPerGb = 1024.0 * 1024.0 * 1024.0
    val ramUsedGb = (snapshot.memory.usedBytes / bytesPerGb).toFloat().coerceAtLeast(0f)
    val ramTotalGb = (snapshot.memory.totalBytes / bytesPerGb).toFloat().coerceAtLeast(0f)
    val ramUsedPercent = snapshot.memory.usedPercent.coerceIn(0f, 100f)

    val storageFreeGb = (snapshot.storage.availableBytes / bytesPerGb).toFloat().coerceAtLeast(0f)
    val storageTotalGb = (snapshot.storage.totalBytes / bytesPerGb).toFloat().coerceAtLeast(0f)
    val storageUsedPercent = snapshot.storage.usedPercent.coerceIn(0f, 100f)

    val batteryPercent = (healthReport?.batteryPercent ?: snapshot.batteryPercent).coerceIn(0, 100)
    val batteryTemp = (healthReport?.batteryTempCelsius ?: snapshot.batteryTempCelsius)
      ?.takeIf { it in -20f..110f }
    val batteryStatus = sanitizeText(healthReport?.batteryStatusLabel ?: "Unknown", maxLen = 28)
    val batteryHealth = sanitizeText(healthReport?.batteryHealthLabel ?: "Good", maxLen = 28)

    // Intentionally omit ssidOrCarrier, ipAddress, and gatewayAddress for strict privacy
    val networkTransport = sanitizeText(network?.transportType?.label ?: "Unknown", maxLen = 24)
    val networkSignalPercent = (network?.signalStrengthPercent ?: 0).coerceIn(0, 100)
    val isNetworkMetered = network?.isMetered == true

    val criticalPermCount = permissionAudit?.criticalRiskCount ?: 0
    val highPermCount = permissionAudit?.highRiskCount ?: 0
    val totalGrantedDangerous = permissionAudit?.totalGrantedDangerousPermissions ?: 0

    // Only include top 5 flagged risk summaries (Critical/High apps only, no benign package list)
    val flaggedRiskSummaries = buildList {
      permissionAudit?.auditedApps
        ?.filter { it.riskLevel == AccessRiskLevel.CRITICAL || it.riskLevel == AccessRiskLevel.HIGH }
        ?.take(5)
        ?.forEach { app ->
          val categories = app.topCategories.take(2).joinToString("/") { it.title }
          val sideloadTag = if (app.isSideloaded) ", sideloaded" else ""
          val entry = "${sanitizeText(app.appName, 36)} (${app.riskLevel.label} risk, score ${app.riskScore}, ${app.grantedDangerousCount} granted: ${sanitizeText(categories, 48)}$sideloadTag)"
          add(entry.take(140))
        }
      if (isEmpty()) {
        securityReport?.flaggedApps?.take(3)?.forEach { app ->
          val entry = "${sanitizeText(app.appName, 36)} (${app.severity.label}, score ${app.riskScore}: ${sanitizeText(app.reason, 70)})"
          add(entry.take(140))
        }
      }
    }

    val malwareCritical = securityReport?.criticalCount ?: 0
    val malwareWarning = securityReport?.warningCount ?: 0
    val rootDetected = healthReport?.rootCheck?.isRooted == true

    val tempText = batteryTemp?.let { String.format(Locale.US, "%.1f°C", it) } ?: "Unavailable"
    val peakGhzText = peakCoreGhz?.let { String.format(Locale.US, "%.2f GHz", it) } ?: "N/A"

    val previewLines = listOf(
      "Hardware: $deviceModel · Android $androidVersion",
      "CPU: ${String.format(Locale.US, "%.0f%%", cpuPercent)} load (peak $peakGhzText) · Health: ${snapshot.healthStatus.label}",
      "Memory: ${String.format(Locale.US, "%.1f / %.1f GB (%.0f%%)", ramUsedGb, ramTotalGb, ramUsedPercent)}",
      "Storage: ${String.format(Locale.US, "%.1f GB free of %.1f GB (%.0f%% used)", storageFreeGb, storageTotalGb, storageUsedPercent)}",
      "Battery: $batteryPercent% · $tempText · $batteryStatus ($batteryHealth)",
      "Network: $networkTransport · Signal $networkSignalPercent% · Metered: ${if (isNetworkMetered) "Yes" else "No"} (SSID & IP stripped)",
      "Security: $criticalPermCount critical / $highPermCount high permission apps · $malwareCritical critical / $malwareWarning warning alerts · Rooted: ${if (rootDetected) "Yes" else "No"}",
    )

    val formattedPrompt = buildString {
      appendLine("SANITIZED ANDROID TELEMETRY SNAPSHOT (PII, UIDs, SSIDs, IPs & benign apps removed):")
      appendLine("- Device: $deviceModel (Android $androidVersion)")
      appendLine("- CPU Load: ${String.format(Locale.US, "%.1f%%", cpuPercent)} (peak clock: $peakGhzText, posture: ${snapshot.healthStatus.label})")
      appendLine("- RAM: ${String.format(Locale.US, "%.2f GB / %.2f GB (%.1f%% used)", ramUsedGb, ramTotalGb, ramUsedPercent)}")
      appendLine("- Storage: ${String.format(Locale.US, "%.2f GB free / %.2f GB total (%.1f%% used)", storageFreeGb, storageTotalGb, storageUsedPercent)}")
      appendLine("- Battery: $batteryPercent%, temp=$tempText, status=$batteryStatus, health=$batteryHealth")
      appendLine("- Network: transport=$networkTransport, signal=$networkSignalPercent%, metered=$isNetworkMetered")
      appendLine("- Permission Audit: criticalRiskApps=$criticalPermCount, highRiskApps=$highPermCount, totalGrantedDangerous=$totalGrantedDangerous")
      appendLine("- Malware & Integrity: criticalAlerts=$malwareCritical, warningAlerts=$malwareWarning, rootDetected=$rootDetected")
      if (flaggedRiskSummaries.isNotEmpty()) {
        appendLine("- Top Flagged Risk Summaries:")
        flaggedRiskSummaries.forEach { summary ->
          appendLine("  * $summary")
        }
      } else {
        appendLine("- Top Flagged Risk Summaries: None detected")
      }
    }.trim()

    return SanitizedTelemetryContext(
      deviceModel = deviceModel,
      androidVersion = androidVersion,
      cpuPercent = cpuPercent,
      peakCoreGhz = peakCoreGhz,
      ramUsedPercent = ramUsedPercent,
      ramUsedGb = ramUsedGb,
      ramTotalGb = ramTotalGb,
      storageUsedPercent = storageUsedPercent,
      storageFreeGb = storageFreeGb,
      storageTotalGb = storageTotalGb,
      batteryPercent = batteryPercent,
      batteryTempCelsius = batteryTemp,
      batteryStatus = batteryStatus,
      batteryHealth = batteryHealth,
      networkTransport = networkTransport,
      networkSignalPercent = networkSignalPercent,
      isNetworkMetered = isNetworkMetered,
      criticalPermissionAppsCount = criticalPermCount,
      highPermissionAppsCount = highPermCount,
      totalGrantedDangerousPermissions = totalGrantedDangerous,
      flaggedRiskSummaries = flaggedRiskSummaries,
      malwareCriticalCount = malwareCritical,
      malwareWarningCount = malwareWarning,
      rootDetected = rootDetected,
      previewLines = previewLines,
      formattedPromptSummary = formattedPrompt,
    )
  }

  private fun estimateCpuFromCores(snapshot: SystemSnapshot): Float {
    val peakKhz = snapshot.coreFrequencies.maxOfOrNull { it.currentKhz } ?: return 22f
    return (peakKhz / 30_000f).coerceIn(5f, 95f)
  }

  companion object {
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val IPV4_REGEX = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
    private val CONTROL_CHARS_REGEX = Regex("[\\p{Cntrl}]+")

    fun sanitizeText(raw: String, maxLen: Int): String {
      return raw
        .replace(EMAIL_REGEX, "[redacted-email]")
        .replace(IPV4_REGEX, "[redacted-ip]")
        .replace(CONTROL_CHARS_REGEX, " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(maxLen)
    }
  }
}
