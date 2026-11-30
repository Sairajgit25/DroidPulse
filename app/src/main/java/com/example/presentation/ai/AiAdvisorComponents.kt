package com.example.presentation.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AiChatMessage
import com.example.domain.model.AiChatRole
import com.example.domain.model.AiHealthDiagnosis
import com.example.domain.model.AiHealthGrade
import com.example.domain.model.AiInferenceSource
import com.example.domain.model.AiQuickActionType
import com.example.domain.model.AiRecommendation
import com.example.domain.model.AiRecommendationCategory
import com.example.domain.model.AiRecommendationPriority
import com.example.domain.model.CloudAiDiagnosisRecord
import com.example.domain.model.OnDeviceAvailability
import com.example.domain.model.OnDeviceModelInfo
import com.example.domain.model.OnDeviceTestResult
import com.example.domain.model.SanitizedTelemetryContext
import com.example.presentation.common.BotanicalCard
import com.example.presentation.common.BotanicalInnerTile
import com.example.presentation.common.Formatters
import com.example.presentation.common.StatusPillBadge
import com.example.presentation.common.TactileButtonTone
import com.example.presentation.common.TactilePillButton
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.MonoMetricSmall
import java.util.Locale

@Composable
fun OnDeviceNanoStatusCard(
  info: OnDeviceModelInfo,
  isTesting: Boolean,
  isDownloading: Boolean,
  downloadBytesCompleted: Long,
  downloadBytesTotal: Long,
  testResult: OnDeviceTestResult?,
  onRefresh: () -> Unit,
  onTestAndEnsure: () -> Unit,
  onDownloadOnly: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalTelemetryColors.current
  val (badgeText, badgeBg, badgeFg) = when (info.availability) {
    OnDeviceAvailability.AVAILABLE -> Triple("Offline Ready", colors.primaryFixed, colors.onPrimaryFixed)
    OnDeviceAvailability.DOWNLOADABLE -> Triple("Downloadable", colors.tertiaryFixed, colors.onTertiaryFixed)
    OnDeviceAvailability.DOWNLOADING -> Triple("Downloading", colors.secondaryFixed, colors.onSecondaryFixed)
    OnDeviceAvailability.CHECKING -> Triple("Checking…", colors.innerTileSurface, MaterialTheme.colorScheme.onSurfaceVariant)
    OnDeviceAvailability.UNAVAILABLE -> Triple("Unavailable", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
  }

  BotanicalCard(
    modifier = modifier.testTag("ai_on_device_card"),
    cornerRadius = 22.dp,
    contentPadding = 16.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (info.isOnline) Icons.Filled.Memory else Icons.Filled.CloudOff,
          contentDescription = null,
          tint = badgeFg,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.ai_on_device_title),
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text = if (info.modelName != null) {
            "${info.activeTier.label} · ${if (info.isOnline) "Online" else "Offline"}"
          } else {
            "${if (info.isAiCoreInstalled) "AICore Detected" else "AICore Not Found"} · ${if (info.isOnline) "Online" else "Offline"}"
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      StatusPillBadge(
        text = badgeText,
        containerColor = badgeBg,
        contentColor = badgeFg,
        showDot = info.availability == OnDeviceAvailability.AVAILABLE,
      )
      IconButton(
        onClick = onRefresh,
        enabled = !isTesting && !isDownloading,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("ai_refresh_on_device_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Refresh,
          contentDescription = stringResource(R.string.ai_refresh_on_device_cd),
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = info.statusMessage,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("ai_on_device_status_text"),
    )

    if (isDownloading) {
      Spacer(modifier = Modifier.height(10.dp))
      val fraction = if (downloadBytesTotal > 0L) {
        (downloadBytesCompleted.toFloat() / downloadBytesTotal.toFloat()).coerceIn(0f, 1f)
      } else {
        null
      }
      if (fraction != null) {
        LinearProgressIndicator(
          progress = { fraction },
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .testTag("ai_download_progress"),
        )
      } else {
        LinearProgressIndicator(
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .testTag("ai_download_progress"),
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
      val downloadedMb = downloadBytesCompleted / (1024f * 1024f)
      val totalMb = downloadBytesTotal / (1024f * 1024f)
      Text(
        text = if (downloadBytesTotal > 0L) {
          String.format(Locale.US, "Downloading Gemini Nano model: %.1f / %.1f MB", downloadedMb, totalMb)
        } else {
          "Preparing on-device model download via AICore…"
        },
        style = MonoMetricSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    if (testResult != null) {
      Spacer(modifier = Modifier.height(10.dp))
      BotanicalInnerTile(
        cornerRadius = 14.dp,
        contentPadding = 12.dp,
        containerColor = if (testResult.success) colors.primaryFixed else MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.testTag("ai_on_device_test_result"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = if (testResult.success) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = if (testResult.success) colors.onPrimaryFixed else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = if (testResult.success) {
              val suffix = if (testResult.autoDownloaded) " (Downloaded & Verified)" else ""
              "${testResult.modelName} · ${testResult.latencyMs}ms$suffix"
            } else {
              "On-Device Check: ${testResult.modelName}"
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (testResult.success) colors.onPrimaryFixed else MaterialTheme.colorScheme.onErrorContainer,
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = if (testResult.success) {
            testResult.responsePreview
          } else {
            testResult.errorMessage ?: "On-device inference unavailable."
          },
          style = MaterialTheme.typography.bodySmall,
          color = if (testResult.success) colors.onPrimaryFixed else MaterialTheme.colorScheme.onErrorContainer,
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TactilePillButton(
        text = when {
          isDownloading -> stringResource(R.string.ai_downloading_model)
          isTesting -> stringResource(R.string.ai_testing_on_device)
          else -> stringResource(R.string.ai_test_on_device_cta)
        },
        icon = Icons.Filled.AutoAwesome,
        tone = TactileButtonTone.SECONDARY,
        compact = true,
        enabled = !isTesting && !isDownloading,
        onClick = onTestAndEnsure,
        modifier = Modifier
          .weight(1f)
          .testTag("ai_test_on_device_button"),
      )
      if (info.availability == OnDeviceAvailability.DOWNLOADABLE && !isDownloading) {
        OutlinedButton(
          onClick = onDownloadOnly,
          enabled = !isTesting,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("ai_download_model_button"),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.ai_download_model_cta), maxLines = 1)
        }
      }
    }
  }
}

@Composable
fun SanitizedPrivacyShieldCard(
  sanitizedContext: SanitizedTelemetryContext?,
  isExpanded: Boolean,
  onToggleExpand: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalTelemetryColors.current
  BotanicalCard(
    modifier = modifier.testTag("ai_privacy_shield_card"),
    cornerRadius = 22.dp,
    contentPadding = 14.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(colors.secondaryFixed),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.PrivacyTip,
          contentDescription = null,
          tint = colors.cobalt,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.ai_privacy_banner_title),
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text = stringResource(R.string.ai_privacy_banner_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      TextButton(
        onClick = onToggleExpand,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("ai_toggle_preview_button"),
      ) {
        Text(
          text = if (isExpanded) stringResource(R.string.ai_preview_hide) else stringResource(R.string.ai_preview_show),
          style = MaterialTheme.typography.labelMedium,
        )
        Icon(
          imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    AnimatedVisibility(visible = isExpanded) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp)
          .testTag("ai_sanitized_preview_content"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        BotanicalInnerTile(cornerRadius = 14.dp, contentPadding = 12.dp) {
          val lines = sanitizedContext?.previewLines ?: listOf("Collecting sanitized hardware telemetry…")
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lines.forEach { line ->
              Text(
                text = "• $line",
                style = MonoMetricSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun DiagnosisVerdictCard(
  diagnosis: AiHealthDiagnosis,
  isSavedToCloud: Boolean,
  isSaving: Boolean,
  onSaveToCloud: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalTelemetryColors.current
  val (gradeBg, gradeFg) = gradeBadgeColors(diagnosis.healthGrade)
  val isOnDevice = diagnosis.inferenceSource == AiInferenceSource.ON_DEVICE_NANO

  BotanicalCard(
    modifier = modifier.testTag("ai_diagnosis_verdict_card"),
    cornerRadius = 24.dp,
    contentPadding = 18.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      StatusPillBadge(
        text = diagnosis.healthGrade.label,
        containerColor = gradeBg,
        contentColor = gradeFg,
        showDot = true,
      )
      StatusPillBadge(
        text = diagnosis.inferenceSource.shortLabel,
        containerColor = if (isOnDevice) colors.primaryFixed else colors.secondaryFixed,
        contentColor = if (isOnDevice) colors.onPrimaryFixed else colors.onSecondaryFixed,
        showDot = false,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Text(
      text = diagnosis.headline,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = diagnosis.summary,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "${diagnosis.modelLabel} · ${Formatters.formatRelativeMinutes(diagnosis.generatedAtMillis)}",
        style = MonoMetricSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.width(8.dp))
      if (isSavedToCloud) {
        StatusPillBadge(
          text = "Saved",
          containerColor = colors.primaryFixed,
          contentColor = colors.onPrimaryFixed,
          showDot = true,
        )
      } else {
        OutlinedButton(
          onClick = onSaveToCloud,
          enabled = !isSaving,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("ai_save_diagnosis_button"),
        ) {
          Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isSaving) "Saving…" else stringResource(R.string.ai_save_report_cta))
        }
      }
    }
  }
}

@Composable
fun RecommendationCard(
  rec: AiRecommendation,
  onExecuteAction: (AiQuickActionType) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalTelemetryColors.current
  val (prioBg, prioFg) = when (rec.priority) {
    AiRecommendationPriority.HIGH -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    AiRecommendationPriority.MEDIUM -> colors.tertiaryFixed to colors.onTertiaryFixed
    AiRecommendationPriority.LOW -> colors.primaryFixed to colors.onPrimaryFixed
  }

  BotanicalCard(
    modifier = modifier,
    cornerRadius = 22.dp,
    contentPadding = 16.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.innerTileSurface),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = categoryIcon(rec.category),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = rec.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${rec.category.label} · ${rec.expectedImpact}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.width(8.dp))
      StatusPillBadge(
        text = rec.priority.label,
        containerColor = prioBg,
        contentColor = prioFg,
        showDot = false,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = rec.explanation,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (rec.actionType != AiQuickActionType.NONE) {
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedButton(
        onClick = { onExecuteAction(rec.actionType) },
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(rec.actionType.label)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachStarterPromptsCard(
  onSelectPrompt: (String) -> Unit,
  enabled: Boolean,
) {
  val prompts = listOf(
    "Why is my battery draining fast?",
    "How can I safely free RAM & storage?",
    "Summarize my current security & permission risks",
    "Are my CPU load and thermals healthy right now?",
  )
  BotanicalCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(
        imageVector = Icons.Filled.AutoAwesome,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = "Ask DroidPulse AI Coach",
        style = MaterialTheme.typography.titleMedium,
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "Grounded in your sanitized hardware metrics and risk summary. Prefers on-device Gemini Nano 4 with automatic Cloud Gemini fallback.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      prompts.forEachIndexed { idx, prompt ->
        AssistChip(
          onClick = { if (enabled) onSelectPrompt(prompt) },
          enabled = enabled,
          label = { Text(prompt, maxLines = 2, overflow = TextOverflow.Ellipsis) },
          modifier = Modifier.testTag("ai_starter_prompt_$idx"),
        )
      }
    }
  }
}

@Composable
fun ChatMessageBubble(message: AiChatMessage) {
  val colors = LocalTelemetryColors.current
  val isUser = message.role == AiChatRole.USER

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
  ) {
    BotanicalCard(
      cornerRadius = 20.dp,
      contentPadding = 14.dp,
      containerColor = if (isUser) colors.primaryFixed else colors.cardSurface,
      modifier = Modifier.fillMaxWidth(0.92f),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (isUser) "You" else "DroidPulse AI",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = if (isUser) colors.onPrimaryFixed else MaterialTheme.colorScheme.primary,
        )
        if (!isUser && message.inferenceSource != null) {
          StatusPillBadge(
            text = message.inferenceSource.shortLabel,
            containerColor = colors.innerTileSurface,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            showDot = false,
          )
        }
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = if (message.text.isBlank() && message.isStreaming) "Thinking…" else message.text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isUser) colors.onPrimaryFixed else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
fun SavedAiDiagnosisCard(
  record: CloudAiDiagnosisRecord,
  onDelete: () -> Unit,
) {
  val colors = LocalTelemetryColors.current
  val (gradeBg, gradeFg) = gradeBadgeColors(record.healthGrade)

  BotanicalCard(cornerRadius = 22.dp, contentPadding = 14.dp) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StatusPillBadge(
            text = record.healthGrade.label,
            containerColor = gradeBg,
            contentColor = gradeFg,
            showDot = true,
          )
          StatusPillBadge(
            text = record.inferenceSource.shortLabel,
            containerColor = colors.innerTileSurface,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            showDot = false,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = record.headline,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${record.deviceName} · ${Formatters.formatLogTimestamp(record.createdAtMillis)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = stringResource(R.string.ai_delete_diagnosis_cd),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = record.summary,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "CPU ${String.format(Locale.US, "%.0f%%", record.cpuPercent)} · RAM ${String.format(Locale.US, "%.0f%%", record.ramUsedPercent)} · Storage ${String.format(Locale.US, "%.0f%%", record.storageUsedPercent)} · Bat ${record.batteryLevel}%",
      style = MonoMetricSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    if (record.topRecommendations.isNotEmpty()) {
      Spacer(modifier = Modifier.height(6.dp))
      record.topRecommendations.take(3).forEach { rec ->
        Text(
          text = "• $rec",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun gradeBadgeColors(grade: AiHealthGrade): Pair<Color, Color> {
  val colors = LocalTelemetryColors.current
  return when (grade) {
    AiHealthGrade.OPTIMAL -> colors.primaryFixed to colors.onPrimaryFixed
    AiHealthGrade.GOOD -> colors.secondaryFixed to colors.onSecondaryFixed
    AiHealthGrade.ATTENTION -> colors.tertiaryFixed to colors.onTertiaryFixed
    AiHealthGrade.CRITICAL -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
  }
}

private fun categoryIcon(category: AiRecommendationCategory): ImageVector = when (category) {
  AiRecommendationCategory.CPU_THERMAL -> Icons.Filled.Speed
  AiRecommendationCategory.MEMORY -> Icons.Filled.Memory
  AiRecommendationCategory.STORAGE -> Icons.Filled.Storage
  AiRecommendationCategory.BATTERY -> Icons.Filled.BatteryChargingFull
  AiRecommendationCategory.NETWORK -> Icons.Filled.Wifi
  AiRecommendationCategory.SECURITY -> Icons.Filled.Security
}
