package com.example.data.firebase

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import com.example.domain.model.AiChatMessage
import com.example.domain.model.AiChatRole
import com.example.domain.model.AiHealthDiagnosis
import com.example.domain.model.AiHealthGrade
import com.example.domain.model.AiInferenceSource
import com.example.domain.model.AiQuickActionType
import com.example.domain.model.AiRecommendation
import com.example.domain.model.AiRecommendationCategory
import com.example.domain.model.AiRecommendationPriority
import com.example.domain.model.AiRiskExplanation
import com.example.domain.model.AiStreamChunk
import com.example.domain.model.OnDeviceAvailability
import com.example.domain.model.OnDeviceDownloadState
import com.example.domain.model.OnDeviceModelInfo
import com.example.domain.model.OnDeviceModelTier
import com.example.domain.model.OnDeviceTestResult
import com.example.domain.model.SanitizedTelemetryContext
import com.example.domain.repository.AiAdvisorRepository
import com.example.domain.usecase.SanitizeTelemetryForAiUseCase
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceExtension
import com.google.firebase.ai.OnDeviceModelOption
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

@OptIn(PublicPreviewAPI::class)
@Singleton
class AiAdvisorRepositoryImpl @Inject constructor(
  @ApplicationContext private val context: Context,
) : AiAdvisorRepository {

  private fun ensureFirebaseReady() {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }
    check(FirebaseApp.getApps(context).isNotEmpty()) {
      "Firebase AI Logic is not initialized on this build."
    }
  }

  private val diagnosisSchema: Schema by lazy {
    Schema.obj(
      properties = mapOf(
        "headline" to Schema.string("Concise 5-to-10 word overall device health verdict"),
        "summary" to Schema.string("2-to-3 sentence synthesis of CPU, RAM, storage, battery, network, and security posture grounded strictly in the provided metrics"),
        "healthGrade" to Schema.enumeration(
          values = listOf("OPTIMAL", "GOOD", "ATTENTION", "CRITICAL"),
          description = "Overall device health grade",
        ),
        "recommendations" to Schema.array(
          items = Schema.obj(
            properties = mapOf(
              "title" to Schema.string("Short actionable optimization title"),
              "explanation" to Schema.string("1-to-2 sentence plain-English explanation citing the relevant sanitized metric"),
              "expectedImpact" to Schema.string("Short expected benefit such as Lower thermal load or Reclaim storage"),
              "priority" to Schema.enumeration(
                values = listOf("HIGH", "MEDIUM", "LOW"),
                description = "Priority tier",
              ),
              "category" to Schema.enumeration(
                values = listOf("CPU_THERMAL", "MEMORY", "STORAGE", "BATTERY", "NETWORK", "SECURITY"),
                description = "System category",
              ),
              "actionType" to Schema.enumeration(
                values = listOf(
                  "BATTERY_SETTINGS",
                  "STORAGE_SETTINGS",
                  "MEMORY_SWEEP",
                  "PERMISSION_AUDIT",
                  "SECURITY_SCAN",
                  "NETWORK_SETTINGS",
                  "NONE",
                ),
                description = "Recommended safe Android or DroidPulse action",
              ),
            ),
          ),
          description = "3 to 5 prioritized, safe, non-destructive Android health and performance recommendations",
          minItems = 2,
          maxItems = 5,
        ),
      ),
    )
  }

  private val cloudStructuredDiagnosisModel: GenerativeModel by lazy {
    ensureFirebaseReady()
    Firebase.ai.generativeModel(
      modelName = CLOUD_MODEL_NAME,
      generationConfig = generationConfig {
        temperature = 0.25f
        maxOutputTokens = 1200
        responseMimeType = "application/json"
        responseSchema = diagnosisSchema
      },
      systemInstruction = content {
        text(
          "You are DroidPulse AI, a privacy-first Android performance and security advisor. " +
            "Analyze ONLY the sanitized device telemetry provided. Never invent metrics, never recommend " +
            "rooting, disabling Google Play Protect, or unsafe third-party booster apps. Keep every " +
            "recommendation practical, accurate for modern Android, and safe.",
        )
      },
      onDeviceConfig = OnDeviceConfig.IN_CLOUD,
    )
  }

  private val cloudOnlyTextModel: GenerativeModel by lazy {
    ensureFirebaseReady()
    Firebase.ai.generativeModel(
      modelName = CLOUD_MODEL_NAME,
      generationConfig = generationConfig {
        temperature = 0.35f
        maxOutputTokens = 650
      },
      systemInstruction = content {
        text(
          "You are DroidPulse AI Coach, a concise, safety-first Android device health and privacy advisor. " +
            "Answer using only the sanitized telemetry context supplied. Give clear, actionable steps for " +
            "standard Android settings and DroidPulse tools. Never suggest rooting or unsafe modifications.",
        )
      },
      onDeviceConfig = OnDeviceConfig.IN_CLOUD,
    )
  }

  // Strictly on-device models for probing, downloading, testing, and guaranteed offline inference.
  private val nano4PreviewOnlyModel: GenerativeModel by lazy {
    buildOnDeviceOnlyModel(OnDeviceModelOption.PREVIEW, maxTokens = 700, temperature = 0.2f)
  }

  private val nano4FastOnlyModel: GenerativeModel by lazy {
    buildOnDeviceOnlyModel(OnDeviceModelOption.PREVIEW_FAST, maxTokens = 700, temperature = 0.2f)
  }

  private val nanoStableOnlyModel: GenerativeModel by lazy {
    buildOnDeviceOnlyModel(OnDeviceModelOption.STABLE, maxTokens = 700, temperature = 0.2f)
  }

  // Hybrid models matching each on-device tier when online fallback is allowed.
  private val hybridPreviewTextModel: GenerativeModel by lazy {
    buildHybridTextModel(OnDeviceModelOption.PREVIEW)
  }

  private val hybridPreviewFastTextModel: GenerativeModel by lazy {
    buildHybridTextModel(OnDeviceModelOption.PREVIEW_FAST)
  }

  private val hybridStableTextModel: GenerativeModel by lazy {
    buildHybridTextModel(OnDeviceModelOption.STABLE)
  }

  private fun buildOnDeviceOnlyModel(
    option: OnDeviceModelOption,
    maxTokens: Int,
    temperature: Float,
  ): GenerativeModel {
    ensureFirebaseReady()
    return Firebase.ai.generativeModel(
      modelName = CLOUD_MODEL_NAME,
      generationConfig = generationConfig {
        this.temperature = temperature
        maxOutputTokens = maxTokens
      },
      systemInstruction = content {
        text(
          "You are DroidPulse AI running offline on-device. Analyze ONLY the sanitized Android telemetry " +
            "provided. Be concise, accurate, and practical. Never suggest rooting or unsafe booster apps.",
        )
      },
      onDeviceConfig = OnDeviceConfig(
        mode = InferenceMode.ONLY_ON_DEVICE,
        maxOutputTokens = maxTokens,
        temperature = temperature,
        modelOption = option,
      ),
    )
  }

  private fun buildHybridTextModel(option: OnDeviceModelOption): GenerativeModel {
    ensureFirebaseReady()
    return Firebase.ai.generativeModel(
      modelName = CLOUD_MODEL_NAME,
      generationConfig = generationConfig {
        temperature = 0.35f
        maxOutputTokens = 650
      },
      systemInstruction = content {
        text(
          "You are DroidPulse AI Coach, a concise, safety-first Android device health and privacy advisor. " +
            "Answer using only the sanitized telemetry context supplied. Give clear, actionable steps for " +
            "standard Android settings and DroidPulse tools. Never suggest rooting or unsafe modifications.",
        )
      },
      onDeviceConfig = OnDeviceConfig(
        mode = InferenceMode.PREFER_ON_DEVICE,
        maxOutputTokens = 650,
        temperature = 0.35f,
        modelOption = option,
      ),
    )
  }

  override fun isAiCoreInstalled(): Boolean {
    return runCatching {
      context.packageManager.getPackageInfo(AICORE_PACKAGE, 0)
      true
    }.getOrDefault(false)
  }

  override fun isDeviceOnline(): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
  }

  private data class TierProbe(
    val tier: OnDeviceModelTier,
    val model: GenerativeModel,
    val extension: OnDeviceExtension?,
    val status: OnDeviceModelStatus,
    val modelName: String?,
  )

  private suspend fun probeAllTiers(): List<TierProbe> {
    val candidates = listOf(
      OnDeviceModelTier.NANO_4_PREVIEW to nano4PreviewOnlyModel,
      OnDeviceModelTier.NANO_4_FAST_PREVIEW to nano4FastOnlyModel,
      OnDeviceModelTier.NANO_STABLE to nanoStableOnlyModel,
    )
    return candidates.map { (tier, model) ->
      val ext = runCatching { model.onDeviceExtension }.getOrNull()
      if (ext == null) {
        TierProbe(
          tier = tier,
          model = model,
          extension = null,
          status = OnDeviceModelStatus.UNAVAILABLE,
          modelName = null,
        )
      } else {
        val status = runCatching { ext.checkStatus() }
          .onFailure { Log.w(TAG, "checkStatus failed for $tier: ${it.message}") }
          .getOrDefault(OnDeviceModelStatus.UNAVAILABLE)
        val rawName = if (status == OnDeviceModelStatus.AVAILABLE) {
          runCatching { ext.getModelName() }.getOrNull()
        } else {
          null
        }
        TierProbe(
          tier = tier,
          model = model,
          extension = ext,
          status = status,
          modelName = rawName,
        )
      }
    }
  }

  override suspend fun checkOnDeviceModelStatus(): OnDeviceModelInfo {
    val aiCoreInstalled = isAiCoreInstalled()
    val online = isDeviceOnline()
    return try {
      val probes = probeAllTiers()
      val available = probes.firstOrNull { it.status == OnDeviceModelStatus.AVAILABLE }
      if (available != null) {
        val displayName = available.modelName?.takeIf { it.isNotBlank() } ?: available.tier.label
        return OnDeviceModelInfo(
          availability = OnDeviceAvailability.AVAILABLE,
          activeTier = available.tier,
          isAiCoreInstalled = aiCoreInstalled,
          isOnline = online,
          modelName = displayName,
          statusMessage = "${available.tier.label} ($displayName) is downloaded and ready for offline on-device AI.",
        )
      }

      val downloading = probes.firstOrNull { it.status == OnDeviceModelStatus.DOWNLOADING }
      if (downloading != null) {
        return OnDeviceModelInfo(
          availability = OnDeviceAvailability.DOWNLOADING,
          activeTier = downloading.tier,
          isAiCoreInstalled = aiCoreInstalled,
          isOnline = online,
          statusMessage = "${downloading.tier.label} is currently downloading via Android AICore…",
        )
      }

      val downloadable = probes.firstOrNull { it.status == OnDeviceModelStatus.DOWNLOADABLE }
      if (downloadable != null) {
        return OnDeviceModelInfo(
          availability = OnDeviceAvailability.DOWNLOADABLE,
          activeTier = downloadable.tier,
          isAiCoreInstalled = aiCoreInstalled,
          isOnline = online,
          statusMessage = "${downloadable.tier.label} is supported and ready to download for offline AI.",
        )
      }

      val hasExtension = probes.any { it.extension != null }
      val unavailableReason = when {
        !hasExtension ->
          "On-device AI SDK extension failed to initialize on this build."
        !aiCoreInstalled ->
          "Android AICore (com.google.android.aicore) is not installed on this device (${Build.MODEL}, Android ${Build.VERSION.RELEASE}). On-device Gemini Nano requires a supported AICore device; Cloud Gemini will be used while online."
        else ->
          "AICore is installed, but neither Gemini Nano 4 Preview nor Stable Gemini Nano is provisioned for ${Build.MODEL}. If testing Nano 4 Preview, enroll in the AICore Developer Preview or use a supported Pixel/Android AICore device."
      }
      OnDeviceModelInfo(
        availability = OnDeviceAvailability.UNAVAILABLE,
        activeTier = OnDeviceModelTier.NONE,
        isAiCoreInstalled = aiCoreInstalled,
        isOnline = online,
        statusMessage = unavailableReason,
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Log.e(TAG, "Failed to check on-device Gemini Nano status", e)
      OnDeviceModelInfo(
        availability = OnDeviceAvailability.UNAVAILABLE,
        activeTier = OnDeviceModelTier.NONE,
        isAiCoreInstalled = aiCoreInstalled,
        isOnline = online,
        statusMessage = formatAiError(e, "Unable to query AICore on-device model status."),
      )
    }
  }

  override fun downloadOnDeviceModel(): Flow<OnDeviceDownloadState> = flow {
    val probes = probeAllTiers()
    val available = probes.firstOrNull { it.status == OnDeviceModelStatus.AVAILABLE }
    if (available != null) {
      runCatching { available.extension?.warmUp() }
      emit(OnDeviceDownloadState.Completed(checkOnDeviceModelStatus()))
      return@flow
    }

    val target = probes.firstOrNull { it.status == OnDeviceModelStatus.DOWNLOADABLE }
      ?: probes.firstOrNull { it.status == OnDeviceModelStatus.DOWNLOADING }

    if (target == null || target.extension == null) {
      val info = checkOnDeviceModelStatus()
      emit(OnDeviceDownloadState.Failed(info.statusMessage, info))
      return@flow
    }

    if (!isDeviceOnline()) {
      val info = checkOnDeviceModelStatus()
      emit(
        OnDeviceDownloadState.Failed(
          "No internet connection. Connect to Wi-Fi or mobile data to download ${target.tier.label} for offline use.",
          info,
        ),
      )
      return@flow
    }

    var totalBytes = 0L
    var finishedWithError: String? = null
    target.extension.download()
      .catch { err ->
        if (err is CancellationException) throw err
        Log.e(TAG, "On-device model download stream error", err)
        finishedWithError = err.localizedMessage ?: "On-device model download failed."
      }
      .collect { status ->
        when (status) {
          is DownloadStatus.DownloadStarted -> {
            totalBytes = status.bytesToDownload
            emit(OnDeviceDownloadState.Started(bytesToDownload = totalBytes, tier = target.tier))
          }
          is DownloadStatus.DownloadInProgress -> {
            emit(
              OnDeviceDownloadState.InProgress(
                totalBytesDownloaded = status.totalBytesDownloaded,
                bytesToDownload = totalBytes,
                tier = target.tier,
              ),
            )
          }
          is DownloadStatus.DownloadCompleted -> {
            runCatching { target.extension.warmUp() }
          }
          is DownloadStatus.DownloadFailed -> {
            finishedWithError = status.exception.localizedMessage ?: "Model download failed."
          }
          else -> Unit
        }
      }

    val updatedInfo = checkOnDeviceModelStatus()
    if (finishedWithError != null || updatedInfo.availability != OnDeviceAvailability.AVAILABLE) {
      val errMsg = finishedWithError ?: updatedInfo.statusMessage
      emit(OnDeviceDownloadState.Failed(errMsg, updatedInfo))
    } else {
      emit(OnDeviceDownloadState.Completed(updatedInfo))
    }
  }

  override suspend fun runOnDeviceSelfTest(): OnDeviceTestResult {
    val info = checkOnDeviceModelStatus()
    if (info.availability != OnDeviceAvailability.AVAILABLE) {
      return OnDeviceTestResult(
        success = false,
        tier = info.activeTier,
        modelName = info.modelName ?: info.activeTier.label,
        latencyMs = 0L,
        responsePreview = "",
        errorMessage = info.statusMessage,
      )
    }

    val model = onDeviceOnlyModelForTier(info.activeTier)
    val startNs = System.nanoTime()
    return try {
      runCatching { model.onDeviceExtension?.warmUp() }
      val response = withTimeout(AI_TIMEOUT_MS) {
        model.generateContent(
          "Reply in one short sentence confirming DroidPulse on-device AI inference is working.",
        )
      }
      val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
      val replyText = response.text?.trim().orEmpty()
      if (replyText.isBlank()) {
        OnDeviceTestResult(
          success = false,
          tier = info.activeTier,
          modelName = info.modelName ?: info.activeTier.label,
          latencyMs = latencyMs,
          responsePreview = "",
          errorMessage = "On-device model returned an empty response.",
        )
      } else {
        OnDeviceTestResult(
          success = true,
          tier = info.activeTier,
          modelName = info.modelName ?: info.activeTier.label,
          latencyMs = latencyMs,
          responsePreview = replyText.take(200),
        )
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Log.e(TAG, "On-device AI self-test failed", e)
      OnDeviceTestResult(
        success = false,
        tier = info.activeTier,
        modelName = info.modelName ?: info.activeTier.label,
        latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L),
        responsePreview = "",
        errorMessage = formatAiError(e, "On-device inference test failed."),
      )
    }
  }

  private fun onDeviceOnlyModelForTier(tier: OnDeviceModelTier): GenerativeModel = when (tier) {
    OnDeviceModelTier.NANO_4_PREVIEW -> nano4PreviewOnlyModel
    OnDeviceModelTier.NANO_4_FAST_PREVIEW -> nano4FastOnlyModel
    OnDeviceModelTier.NANO_STABLE -> nanoStableOnlyModel
    OnDeviceModelTier.NONE -> nano4PreviewOnlyModel
  }

  private fun hybridTextModelForTier(tier: OnDeviceModelTier): GenerativeModel = when (tier) {
    OnDeviceModelTier.NANO_4_PREVIEW -> hybridPreviewTextModel
    OnDeviceModelTier.NANO_4_FAST_PREVIEW -> hybridPreviewFastTextModel
    OnDeviceModelTier.NANO_STABLE -> hybridStableTextModel
    OnDeviceModelTier.NONE -> hybridPreviewTextModel
  }

  override suspend fun analyzeDeviceHealth(
    telemetryContext: SanitizedTelemetryContext,
    preferOnDevice: Boolean,
  ): Result<AiHealthDiagnosis> {
    val online = isDeviceOnline()
    val modelInfo = if (preferOnDevice) checkOnDeviceModelStatus() else null

    if (preferOnDevice && modelInfo?.availability == OnDeviceAvailability.AVAILABLE) {
      val onDeviceResult = runOnDeviceDiagnosis(telemetryContext, modelInfo)
      if (onDeviceResult.isSuccess || !online) {
        return onDeviceResult
      }
      Log.w(
        TAG,
        "On-device diagnosis fell back to Cloud Gemini: ${onDeviceResult.exceptionOrNull()?.message}",
      )
    } else if (!online) {
      val offlineMsg = modelInfo?.statusMessage
        ?: "Device is offline and cloud-only mode is enabled."
      return Result.failure(IllegalStateException(offlineMsg))
    }

    return runCloudStructuredDiagnosis(telemetryContext)
  }

  private suspend fun runOnDeviceDiagnosis(
    telemetryContext: SanitizedTelemetryContext,
    modelInfo: OnDeviceModelInfo,
  ): Result<AiHealthDiagnosis> {
    return try {
      val onDeviceModel = onDeviceOnlyModelForTier(modelInfo.activeTier)
      runCatching { onDeviceModel.onDeviceExtension?.warmUp() }
      val prompt = buildString {
        appendLine("Analyze this sanitized Android telemetry and reply ONLY with a valid JSON object (no markdown fences).")
        appendLine("Required JSON keys:")
        appendLine("- headline: concise 5-10 word verdict")
        appendLine("- summary: 2 sentence overview grounded in the metrics")
        appendLine("- healthGrade: one of OPTIMAL, GOOD, ATTENTION, CRITICAL")
        appendLine("- recommendations: array of 3 objects, each with title, explanation, expectedImpact, priority (HIGH|MEDIUM|LOW), category (CPU_THERMAL|MEMORY|STORAGE|BATTERY|NETWORK|SECURITY), actionType (BATTERY_SETTINGS|STORAGE_SETTINGS|MEMORY_SWEEP|PERMISSION_AUDIT|SECURITY_SCAN|NETWORK_SETTINGS|NONE)")
        appendLine()
        appendLine(telemetryContext.formattedPromptSummary.take(2200))
      }

      val response = withTimeout(AI_TIMEOUT_MS) {
        onDeviceModel.generateContent(prompt)
      }
      val rawText = response.text?.trim()
      if (rawText.isNullOrEmpty()) {
        return Result.failure(IllegalStateException("On-device Gemini Nano returned an empty diagnosis."))
      }

      val displayLabel = modelInfo.modelName?.let { "${modelInfo.activeTier.label} ($it)" }
        ?: modelInfo.activeTier.label
      val diagnosis = DiagnosisJsonParser.parseOrWrap(
        rawText = rawText,
        inferenceSource = AiInferenceSource.ON_DEVICE_NANO,
        modelLabel = displayLabel,
      )
      Result.success(diagnosis)
    } catch (te: TimeoutCancellationException) {
      Log.e(TAG, "On-device AI health diagnosis timed out", te)
      Result.failure(IllegalStateException("On-device diagnosis timed out. Please retry."))
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Log.e(TAG, "On-device AI health diagnosis failed: ${e.message}", e)
      Result.failure(
        IllegalStateException(formatAiError(e, "On-device diagnosis failed.")),
      )
    }
  }

  private suspend fun runCloudStructuredDiagnosis(
    telemetryContext: SanitizedTelemetryContext,
  ): Result<AiHealthDiagnosis> {
    return try {
      val prompt = buildString {
        appendLine("Analyze this sanitized Android device health telemetry and return a structured JSON diagnosis.")
        appendLine()
        appendLine(telemetryContext.formattedPromptSummary)
        appendLine()
        appendLine("Provide 3 to 5 prioritized recommendations ordered from highest to lowest impact.")
      }

      val response = withTimeout(AI_TIMEOUT_MS) {
        cloudStructuredDiagnosisModel.generateContent(prompt)
      }

      val rawJson = response.text?.trim()
      if (rawJson.isNullOrEmpty()) {
        val err = IllegalStateException("AI returned an empty diagnosis response.")
        Log.e(TAG, "Empty structured diagnosis from Firebase AI Logic", err)
        return Result.failure(err)
      }

      val source = mapInferenceSource(response.inferenceSource)
      val diagnosis = DiagnosisJsonParser.parseOrWrap(
        rawText = rawJson,
        inferenceSource = source,
        modelLabel = modelLabelFor(source),
      )
      Result.success(diagnosis)
    } catch (te: TimeoutCancellationException) {
      Log.e(TAG, "AI health diagnosis timed out after ${AI_TIMEOUT_MS}ms", te)
      Result.failure(
        IllegalStateException("AI health diagnosis timed out. Check your connection and try again."),
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Log.e(TAG, "AI health diagnosis failed: ${e.message}", e)
      Result.failure(
        IllegalStateException(formatAiError(e, "Unable to generate AI health diagnosis.")),
      )
    }
  }

  override suspend fun explainAppRisk(
    appName: String,
    riskLevelLabel: String,
    riskScore: Int,
    isSideloaded: Boolean,
    categories: List<String>,
    grantedPermissions: List<String>,
    reasonSummary: String,
    preferOnDevice: Boolean,
  ): Result<AiRiskExplanation> {
    return try {
      val online = isDeviceOnline()
      val modelInfo = if (preferOnDevice) checkOnDeviceModelStatus() else null
      val model = selectTextModel(preferOnDevice = preferOnDevice, online = online, modelInfo = modelInfo)

      val safeApp = SanitizeTelemetryForAiUseCase.sanitizeText(appName, 48).ifBlank { "Selected App" }
      val safeRisk = SanitizeTelemetryForAiUseCase.sanitizeText(riskLevelLabel, 24)
      val safeCats = categories.take(5).joinToString(", ") {
        SanitizeTelemetryForAiUseCase.sanitizeText(it, 36)
      }.ifBlank { "General runtime access" }
      val safePerms = grantedPermissions.take(8).joinToString(", ") {
        SanitizeTelemetryForAiUseCase.sanitizeText(it, 48)
      }.ifBlank { "No granted dangerous permissions listed" }
      val safeReason = SanitizeTelemetryForAiUseCase.sanitizeText(reasonSummary, 180)

      val prompt = buildString {
        appendLine("Explain this Android app's privacy and security risk in clear, calm, plain language (3 to 5 short bullet points max).")
        appendLine("Include: (1) what these permissions allow, (2) why the risk tier was assigned, and (3) safe steps the user can take in Android App Info settings.")
        appendLine()
        appendLine("- App Name: $safeApp")
        appendLine("- Risk Tier: $safeRisk (score $riskScore/100)")
        appendLine("- Sideloaded outside Play Store: ${if (isSideloaded) "Yes" else "No"}")
        appendLine("- Sensitive Categories: $safeCats")
        appendLine("- Flagged/Granted Permissions: $safePerms")
        appendLine("- Detector Summary: $safeReason")
      }

      val response = withTimeout(AI_TIMEOUT_MS) {
        model.generateContent(prompt)
      }

      val text = response.text?.trim()
      if (text.isNullOrEmpty()) {
        val err = IllegalStateException("AI returned an empty risk explanation.")
        Log.e(TAG, "Empty risk explanation from Firebase AI Logic", err)
        return Result.failure(err)
      }

      val source = mapInferenceSource(response.inferenceSource)
      val label = if (source == AiInferenceSource.ON_DEVICE_NANO && modelInfo != null && modelInfo.activeTier != OnDeviceModelTier.NONE) {
        modelInfo.activeTier.label
      } else {
        modelLabelFor(source)
      }
      Result.success(
        AiRiskExplanation(
          appName = safeApp,
          riskLevelLabel = safeRisk,
          explanation = text,
          inferenceSource = source,
          modelLabel = label,
          generatedAtMillis = System.currentTimeMillis(),
        ),
      )
    } catch (te: TimeoutCancellationException) {
      Log.e(TAG, "AI risk explanation timed out", te)
      Result.failure(
        IllegalStateException("AI explanation timed out. Please retry in a moment."),
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Log.e(TAG, "AI risk explanation failed: ${e.message}", e)
      Result.failure(
        IllegalStateException(formatAiError(e, "Unable to explain this risk right now.")),
      )
    }
  }

  override fun streamCoachReply(
    telemetryContext: SanitizedTelemetryContext,
    history: List<AiChatMessage>,
    userMessage: String,
    preferOnDevice: Boolean,
  ): Flow<AiStreamChunk> = flow {
    val safeQuestion = SanitizeTelemetryForAiUseCase.sanitizeText(userMessage, 400)
    require(safeQuestion.isNotBlank()) { "Please enter a question for DroidPulse AI Coach." }

    val online = isDeviceOnline()
    val modelInfo = if (preferOnDevice) checkOnDeviceModelStatus() else null
    val model = selectTextModel(preferOnDevice = preferOnDevice, online = online, modelInfo = modelInfo)

    val prompt = buildString {
      appendLine(telemetryContext.formattedPromptSummary.take(2400))
      appendLine()
      val recentHistory = history
        .filter { !it.isStreaming && it.text.isNotBlank() }
        .takeLast(4)
      if (recentHistory.isNotEmpty()) {
        appendLine("RECENT CONVERSATION:")
        recentHistory.forEach { msg ->
          val roleTag = if (msg.role == AiChatRole.USER) "User" else "Coach"
          appendLine("$roleTag: ${SanitizeTelemetryForAiUseCase.sanitizeText(msg.text, 220)}")
        }
        appendLine()
      }
      appendLine("USER QUESTION: $safeQuestion")
      appendLine("Respond concisely with practical, safe Android guidance grounded in the telemetry above.")
    }

    try {
      withTimeout(AI_TIMEOUT_MS) {
        model.generateContentStream(prompt).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) {
            emit(
              AiStreamChunk(
                deltaText = delta,
                inferenceSource = mapInferenceSource(chunk.inferenceSource),
              ),
            )
          }
        }
      }
    } catch (te: TimeoutCancellationException) {
      Log.e(TAG, "AI Coach streaming timed out", te)
      throw IllegalStateException("AI Coach response timed out. Please try again.")
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Log.e(TAG, "AI Coach streaming failed: ${e.message}", e)
      throw IllegalStateException(formatAiError(e, "AI Coach could not generate a reply."))
    }
  }

  private fun selectTextModel(
    preferOnDevice: Boolean,
    online: Boolean,
    modelInfo: OnDeviceModelInfo?,
  ): GenerativeModel {
    if (!preferOnDevice) {
      if (!online) {
        throw IllegalStateException("Device is offline and cloud-only AI mode is active.")
      }
      return cloudOnlyTextModel
    }

    return if (!online) {
      if (modelInfo?.availability == OnDeviceAvailability.AVAILABLE) {
        onDeviceOnlyModelForTier(modelInfo.activeTier)
      } else {
        throw IllegalStateException(
          modelInfo?.statusMessage
            ?: "You are offline and the on-device Gemini Nano model is not ready.",
        )
      }
    } else {
      if (modelInfo?.availability == OnDeviceAvailability.AVAILABLE) {
        hybridTextModelForTier(modelInfo.activeTier)
      } else {
        cloudOnlyTextModel
      }
    }
  }

  private fun mapInferenceSource(source: InferenceSource?): AiInferenceSource =
    if (source == InferenceSource.ON_DEVICE) {
      AiInferenceSource.ON_DEVICE_NANO
    } else {
      AiInferenceSource.CLOUD_GEMINI
    }

  private fun modelLabelFor(source: AiInferenceSource): String =
    when (source) {
      AiInferenceSource.ON_DEVICE_NANO -> "Gemini Nano 4 (On-Device)"
      AiInferenceSource.CLOUD_GEMINI -> "Gemini 3.8 Flash (Cloud)"
    }

  private fun formatAiError(error: Exception, fallback: String): String {
    val msg = error.localizedMessage?.trim().orEmpty()
    return if (msg.isNotBlank()) msg else fallback
  }

  companion object {
    private const val TAG = "AiAdvisorRepo"
    private const val CLOUD_MODEL_NAME = "gemini-3.8-flash"
    private const val AICORE_PACKAGE = "com.google.android.aicore"
    private const val AI_TIMEOUT_MS = 60_000L
  }
}

internal object DiagnosisJsonParser {
  fun extractJsonObject(rawText: String): String? {
    val trimmed = rawText.trim()
    val start = trimmed.indexOf('{')
    val end = trimmed.lastIndexOf('}')
    if (start >= 0 && end > start) {
      return trimmed.substring(start, end + 1)
    }
    return null
  }

  fun parseOrWrap(
    rawText: String,
    inferenceSource: AiInferenceSource,
    modelLabel: String,
  ): AiHealthDiagnosis {
    val candidateJson = extractJsonObject(rawText)
    if (candidateJson != null) {
      val parsed = runCatching { parseJson(candidateJson, inferenceSource, modelLabel) }.getOrNull()
      if (parsed != null) return parsed
    }

    // If an on-device model replied in plain prose without strict JSON braces, preserve its real output cleanly.
    val cleanProse = rawText
      .replace("```json", "")
      .replace("```", "")
      .trim()
    return AiHealthDiagnosis(
      headline = "On-Device Device Health Assessment",
      summary = cleanProse.take(600),
      healthGrade = AiHealthGrade.GOOD,
      recommendations = listOf(
        AiRecommendation(
          id = "rec_ondevice_${UUID.randomUUID().toString().take(6)}",
          title = "Review On-Device Health Guidance",
          explanation = cleanProse.take(320),
          expectedImpact = "Offline local telemetry review",
          priority = AiRecommendationPriority.MEDIUM,
          category = AiRecommendationCategory.MEMORY,
          actionType = AiQuickActionType.NONE,
        ),
      ),
      inferenceSource = inferenceSource,
      modelLabel = modelLabel,
      generatedAtMillis = System.currentTimeMillis(),
    )
  }

  private fun parseJson(
    rawJson: String,
    inferenceSource: AiInferenceSource,
    modelLabel: String,
  ): AiHealthDiagnosis {
    val root = JSONObject(rawJson)
    val headline = root.optString("headline").trim().ifBlank { "Device Health Assessment Ready" }.take(160)
    val summary = root.optString("summary").trim().ifBlank { "Telemetry analyzed via $modelLabel." }.take(600)
    val gradeRaw = root.optString("healthGrade").trim().uppercase()
    val grade = AiHealthGrade.entries.firstOrNull { it.name == gradeRaw } ?: AiHealthGrade.GOOD

    val recsArray = root.optJSONArray("recommendations")
    val recommendations = buildList {
      if (recsArray != null) {
        for (i in 0 until recsArray.length().coerceAtMost(8)) {
          val item = recsArray.optJSONObject(i) ?: continue
          val title = item.optString("title").trim().take(120)
          val explanation = item.optString("explanation").trim().take(320)
          if (title.isBlank() || explanation.isBlank()) continue
          val impact = item.optString("expectedImpact").trim().ifBlank { "Improved stability" }.take(100)
          val priority = AiRecommendationPriority.entries
            .firstOrNull { it.name == item.optString("priority").trim().uppercase() }
            ?: AiRecommendationPriority.MEDIUM
          val category = AiRecommendationCategory.entries
            .firstOrNull { it.name == item.optString("category").trim().uppercase() }
            ?: AiRecommendationCategory.MEMORY
          val actionType = AiQuickActionType.entries
            .firstOrNull { it.name == item.optString("actionType").trim().uppercase() }
            ?: AiQuickActionType.NONE

          add(
            AiRecommendation(
              id = "rec_${i}_${UUID.randomUUID().toString().take(6)}",
              title = title,
              explanation = explanation,
              expectedImpact = impact,
              priority = priority,
              category = category,
              actionType = actionType,
            ),
          )
        }
      }
    }

    return AiHealthDiagnosis(
      headline = headline,
      summary = summary,
      healthGrade = grade,
      recommendations = recommendations,
      inferenceSource = inferenceSource,
      modelLabel = modelLabel,
      generatedAtMillis = System.currentTimeMillis(),
    )
  }
}
