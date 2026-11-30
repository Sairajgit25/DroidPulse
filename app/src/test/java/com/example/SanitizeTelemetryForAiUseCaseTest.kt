package com.example

import com.example.domain.model.AccessRiskLevel
import com.example.domain.model.AuditedAppPermissions
import com.example.domain.model.CoreFreq
import com.example.domain.model.FlaggedApp
import com.example.domain.model.HealthReport
import com.example.domain.model.HealthStatus
import com.example.domain.model.MemoryBreakdown
import com.example.domain.model.NetworkDiagnostics
import com.example.domain.model.NetworkSpeed
import com.example.domain.model.NetworkTransportType
import com.example.domain.model.PermissionAuditReport
import com.example.domain.model.PermissionRiskCategory
import com.example.domain.model.RootCheckResult
import com.example.domain.model.SecurityReport
import com.example.domain.model.StorageBreakdown
import com.example.domain.model.SystemSnapshot
import com.example.domain.model.ThreatSeverity
import com.example.domain.usecase.SanitizeTelemetryForAiUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SanitizeTelemetryForAiUseCaseTest {

  private val useCase = SanitizeTelemetryForAiUseCase()

  @Test
  fun invoke_stripsPiiSsidLocalIpAndBenignPackages() {
    val snapshot = SystemSnapshot(
      timestampMillis = 1_700_000_000_000L,
      cpuPercent = 42.5f,
      cpuSource = "/proc/stat",
      coreFrequencies = listOf(CoreFreq(0, 2_400_000L)),
      memory = MemoryBreakdown(
        totalBytes = 8L * 1024 * 1024 * 1024,
        availableBytes = 3L * 1024 * 1024 * 1024,
        cachedBytes = 1L * 1024 * 1024 * 1024,
        swapTotalBytes = 2L * 1024 * 1024 * 1024,
        swapFreeBytes = 1_500_000_000L,
        sourceLabel = "/proc/meminfo",
      ),
      storage = StorageBreakdown(
        totalBytes = 128L * 1024 * 1024 * 1024,
        availableBytes = 40L * 1024 * 1024 * 1024,
        usedBytes = 88L * 1024 * 1024 * 1024,
      ),
      network = NetworkSpeed(
        rxKbps = 1200.0,
        txKbps = 340.0,
        totalRxBytes = 100_000_000L,
        totalTxBytes = 20_000_000L,
      ),
      batteryTempCelsius = 34.2f,
      batteryPercent = 76,
      healthStatus = HealthStatus.WARM,
    )

    val health = HealthReport(
      batteryHealthLabel = "Good",
      batteryStatusLabel = "Discharging",
      batteryPercent = 76,
      batteryTempCelsius = 34.2f,
      batteryVoltageMv = 4100,
      thermalZones = emptyList(),
      usingThermalFallback = false,
      rootCheck = RootCheckResult(
        isRooted = false,
        suBinaryFound = false,
        verifiedBootState = "green",
        magiskDetected = false,
        details = emptyList(),
      ),
      uptimeMillis = 1_000_000L,
      isIgnoringBatteryOptimizations = false,
      deviceManufacturer = "Google",
      deviceModel = "Pixel 8 Pro alice@secretmail.com",
      androidVersion = "16",
    )

    val network = NetworkDiagnostics(
      isConnected = true,
      transportType = NetworkTransportType.WIFI,
      transportLabel = "Wi-Fi",
      bandLabel = "5 GHz",
      signalStrengthPercent = 88,
      signalBars = 4,
      ssidOrCarrier = "MySecretHomeWifi_5G",
      ipAddress = "192.168.1.42",
      gatewayAddress = "192.168.1.1",
      linkSpeedMbps = 866,
      isMetered = false,
    )

    val auditedApps = listOf(
      AuditedAppPermissions(
        packageName = "com.bad.smsstealer",
        appName = "Flashlight Pro 192.168.1.42",
        versionName = "1.0",
        isSystemApp = false,
        installerPackage = null,
        isSideloaded = true,
        dangerousPermissions = emptyList(),
        grantedDangerousCount = 4,
        requestedDangerousCount = 5,
        riskScore = 89,
        riskLevel = AccessRiskLevel.CRITICAL,
        topCategories = listOf(
          PermissionRiskCategory.SMS_AND_CALL_LOGS,
          PermissionRiskCategory.LOCATION,
        ),
        riskSummary = "Sideloaded app reading SMS",
      ),
      AuditedAppPermissions(
        packageName = "com.benign.calculator",
        appName = "Benign Calculator App",
        versionName = "1.0",
        isSystemApp = false,
        installerPackage = "com.android.vending",
        isSideloaded = false,
        dangerousPermissions = emptyList(),
        grantedDangerousCount = 0,
        requestedDangerousCount = 0,
        riskScore = 5,
        riskLevel = AccessRiskLevel.LOW,
        topCategories = emptyList(),
        riskSummary = "Minimal permissions",
      ),
    )

    val auditReport = PermissionAuditReport(
      scannedAtMillis = 1_700_000_000_000L,
      totalInstalledApps = 120,
      appsWithDangerousPermissions = 18,
      totalGrantedDangerousPermissions = 30,
      criticalRiskCount = 1,
      highRiskCount = 0,
      moderateRiskCount = 4,
      lowRiskCount = 13,
      auditedApps = auditedApps,
      categoryBreakdowns = emptyList(),
    )

    val securityReport = SecurityReport(
      scannedAtMillis = 1_700_000_000_000L,
      totalPackagesScanned = 120,
      criticalCount = 1,
      warningCount = 0,
      infoCount = 0,
      flaggedApps = listOf(
        FlaggedApp(
          packageName = "com.bad.smsstealer",
          appName = "Flashlight Pro",
          versionName = "1.0",
          certSha256 = "deadbeef",
          installerPackage = null,
          isSideloaded = true,
          dangerousPermissions = listOf("android.permission.READ_SMS"),
          riskScore = 89,
          severity = ThreatSeverity.CRITICAL,
          reason = "Contacting 10.0.0.55 for bob@evil.org",
        ),
      ),
      permissionGroups = emptyList(),
    )

    val context = useCase(
      snapshot = snapshot,
      healthReport = health,
      network = network,
      permissionAudit = auditReport,
      securityReport = securityReport,
    )

    val prompt = context.formattedPromptSummary
    val joinedPreview = context.previewLines.joinToString("\n")

    assertFalse(prompt.contains("alice@secretmail.com"))
    assertFalse(prompt.contains("MySecretHomeWifi_5G"))
    assertFalse(prompt.contains("192.168.1.42"))
    assertFalse(prompt.contains("192.168.1.1"))
    assertFalse(prompt.contains("Benign Calculator App"))
    assertFalse(prompt.contains("com.benign.calculator"))
    assertFalse(joinedPreview.contains("MySecretHomeWifi_5G"))
    assertFalse(joinedPreview.contains("192.168.1.42"))

    assertTrue(prompt.contains("[redacted-email]"))
    assertTrue(prompt.contains("Flashlight Pro [redacted-ip]"))
    assertTrue(prompt.contains("Wi-Fi"))
    assertEquals(1, context.flaggedRiskSummaries.size)
    assertEquals(1, context.criticalPermissionAppsCount)
  }

  @Test
  fun sanitizeText_redactsEmailsIpsControlCharsAndTruncates() {
    val raw = "  User john.doe@example.com\nconnected\tfrom 172.16.254.1  with extra payload  "
    val sanitized = SanitizeTelemetryForAiUseCase.sanitizeText(raw, maxLen = 60)

    assertFalse(sanitized.contains("john.doe@example.com"))
    assertFalse(sanitized.contains("172.16.254.1"))
    assertFalse(sanitized.contains("\n"))
    assertFalse(sanitized.contains("\t"))
    assertTrue(sanitized.contains("[redacted-email]"))
    assertTrue(sanitized.contains("[redacted-ip]"))
    assertTrue(sanitized.length <= 60)
  }
}
