package com.example.presentation.ai

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AuthUser
import com.example.domain.model.OnDeviceAvailability
import com.example.presentation.common.BotanicalCard
import com.example.presentation.common.BotanicalGradientHeroCard
import com.example.presentation.common.StatusPillBadge
import com.example.presentation.common.TactileButtonTone
import com.example.presentation.common.TactilePillButton
import com.example.ui.theme.LocalTelemetryColors

@Composable
fun AiAdvisorScreen(
  currentUser: AuthUser,
  onNavigateBack: () -> Unit,
  onNavigateToPermissionAudit: () -> Unit,
  onNavigateToSecurityAlerts: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: AiAdvisorViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  LaunchedEffect(currentUser.uid) {
    viewModel.bindUser(currentUser.uid)
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is AiAdvisorEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
        AiAdvisorEffect.OpenBatterySettings -> {
          runCatching { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
            .onFailure {
              runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        }
        AiAdvisorEffect.OpenStorageSettings -> {
          runCatching { context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
        }
        AiAdvisorEffect.OpenNetworkSettings -> {
          runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }
        AiAdvisorEffect.NavigateToPermissionAudit -> onNavigateToPermissionAudit()
        AiAdvisorEffect.NavigateToSecurityAlerts -> onNavigateToSecurityAlerts()
      }
    }
  }

  AiAdvisorContent(
    uiState = uiState,
    snackbarHostState = snackbarHostState,
    onNavigateBack = onNavigateBack,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
private fun AiAdvisorContent(
  uiState: AiAdvisorUiState,
  snackbarHostState: SnackbarHostState,
  onNavigateBack: () -> Unit,
  onEvent: (AiAdvisorEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalTelemetryColors.current

  Box(
    modifier = modifier
      .fillMaxSize()
      .imePadding(),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      LazyColumn(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .testTag("ai_advisor_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Header
        item(key = "ai_header", contentType = "header") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(colors.innerTileSurface)
                .testTag("ai_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.ai_back_cd),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.ai_title),
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = stringResource(R.string.ai_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(
              onClick = { onEvent(AiAdvisorEvent.RefreshTelemetryContext) },
              enabled = !uiState.isLoadingContext,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(colors.innerTileSurface)
                .testTag("ai_refresh_context_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.ai_refresh_telemetry),
              )
            }
          }
        }

        // Hybrid Gemini Nano 4 + Cloud Hero Card
        item(key = "ai_hero", contentType = "hero") {
          val modeLabel = when {
            !uiState.featureEnabled -> "Paused by Policy"
            uiState.onDeviceInfo.availability == OnDeviceAvailability.AVAILABLE && !uiState.onDeviceInfo.isOnline ->
              "Offline · ${uiState.onDeviceInfo.activeTier.label}"
            uiState.preferOnDevicePolicy && uiState.onDeviceInfo.availability == OnDeviceAvailability.AVAILABLE ->
              "Hybrid · ${uiState.onDeviceInfo.activeTier.label}"
            uiState.onDeviceInfo.availability == OnDeviceAvailability.DOWNLOADING ->
              "Downloading Nano Model…"
            uiState.onDeviceInfo.availability == OnDeviceAvailability.DOWNLOADABLE ->
              "Nano Model Downloadable"
            !uiState.onDeviceInfo.isOnline ->
              "Offline · Nano Unavailable"
            uiState.preferOnDevicePolicy -> "Hybrid · Cloud Fallback"
            else -> "Cloud Gemini 3.8 Flash"
          }
          BotanicalGradientHeroCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(colors.primaryFixed),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.AutoAwesome,
                  contentDescription = stringResource(R.string.ai_sparkle_cd),
                  tint = colors.onPrimaryFixed,
                  modifier = Modifier.size(24.dp),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                StatusPillBadge(
                  text = modeLabel,
                  containerColor = colors.innerTileSurface,
                  contentColor = MaterialTheme.colorScheme.primary,
                  showDot = uiState.featureEnabled,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = if (uiState.featureEnabled) {
                    "Actionable health, thermal, memory & security advice with offline Gemini Nano support and Firebase App Check."
                  } else {
                    stringResource(R.string.ai_feature_paused)
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            if (uiState.isAnalyzing) {
              Spacer(modifier = Modifier.height(12.dp))
              LinearProgressIndicator(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
                  .clip(CircleShape),
              )
            }
          }
        }

        // On-Device Gemini Nano 4 Test & Model Download Card
        item(key = "ai_on_device_status", contentType = "on_device") {
          OnDeviceNanoStatusCard(
            info = uiState.onDeviceInfo,
            isTesting = uiState.isTestingOnDevice,
            isDownloading = uiState.isDownloadingModel,
            downloadBytesCompleted = uiState.downloadBytesCompleted,
            downloadBytesTotal = uiState.downloadBytesTotal,
            testResult = uiState.onDeviceTestResult,
            onRefresh = { onEvent(AiAdvisorEvent.RefreshOnDeviceStatus) },
            onTestAndEnsure = { onEvent(AiAdvisorEvent.TestAndEnsureOnDeviceModel) },
            onDownloadOnly = { onEvent(AiAdvisorEvent.DownloadOnDeviceModel) },
          )
        }

        // Sanitized Telemetry Privacy Shield Card (expandable)
        item(key = "ai_privacy_shield", contentType = "privacy") {
          SanitizedPrivacyShieldCard(
            sanitizedContext = uiState.sanitizedContext,
            isExpanded = uiState.isPreviewExpanded,
            onToggleExpand = { onEvent(AiAdvisorEvent.TogglePreviewExpanded) },
          )
        }

        // 3-Tab Switcher (Diagnosis | AI Coach | Saved)
        item(key = "ai_tabs", contentType = "tabs") {
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val tabs = listOf(
              AiAdvisorTab.DIAGNOSIS to R.string.ai_tab_diagnosis,
              AiAdvisorTab.COACH to R.string.ai_tab_coach,
              AiAdvisorTab.HISTORY to R.string.ai_tab_history,
            )
            tabs.forEachIndexed { index, (tab, labelRes) ->
              SegmentedButton(
                selected = uiState.selectedTab == tab,
                onClick = { onEvent(AiAdvisorEvent.SelectTab(tab)) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                modifier = Modifier.testTag("ai_tab_${tab.name.lowercase()}"),
              ) {
                Text(
                  text = stringResource(labelRes),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // Tab Body
        when (uiState.selectedTab) {
          AiAdvisorTab.DIAGNOSIS -> {
            item(key = "ai_diagnosis_controls", contentType = "controls") {
              BotanicalCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(R.string.ai_save_to_cloud_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Switch(
                    checked = uiState.saveToCloudEnabled,
                    onCheckedChange = { onEvent(AiAdvisorEvent.ToggleSaveToCloud(it)) },
                    modifier = Modifier.testTag("ai_save_cloud_switch"),
                  )
                }
                Spacer(modifier = Modifier.height(10.dp))
                TactilePillButton(
                  text = if (uiState.isAnalyzing) {
                    stringResource(R.string.ai_analyzing)
                  } else {
                    stringResource(R.string.ai_run_diagnosis)
                  },
                  icon = Icons.Filled.AutoAwesome,
                  tone = TactileButtonTone.PRIMARY,
                  enabled = uiState.featureEnabled && !uiState.isAnalyzing,
                  onClick = { onEvent(AiAdvisorEvent.RunHealthDiagnosis) },
                  modifier = Modifier.testTag("ai_run_diagnosis_button"),
                )
              }
            }

            uiState.diagnosisError?.let { errorMsg ->
              item(key = "ai_diag_error", contentType = "error") {
                ErrorBannerCard(
                  message = errorMsg,
                  onDismiss = { onEvent(AiAdvisorEvent.DismissErrors) },
                )
              }
            }

            uiState.diagnosis?.let { diagnosis ->
              item(key = "ai_verdict", contentType = "verdict") {
                DiagnosisVerdictCard(
                  diagnosis = diagnosis,
                  isSavedToCloud = uiState.diagnosisSavedToCloud,
                  isSaving = uiState.isSavingDiagnosis,
                  onSaveToCloud = { onEvent(AiAdvisorEvent.SaveCurrentDiagnosis) },
                )
              }

              items(
                items = diagnosis.recommendations,
                key = { it.id },
                contentType = { "recommendation" },
              ) { rec ->
                RecommendationCard(
                  rec = rec,
                  onExecuteAction = { action -> onEvent(AiAdvisorEvent.ExecuteQuickAction(action)) },
                )
              }
            }
          }

          AiAdvisorTab.COACH -> {
            item(key = "ai_coach_starters", contentType = "starters") {
              CoachStarterPromptsCard(
                enabled = uiState.featureEnabled && !uiState.isStreamingChat,
                onSelectPrompt = { prompt -> onEvent(AiAdvisorEvent.SendChatPrompt(prompt)) },
              )
            }

            if (uiState.chatMessages.isNotEmpty()) {
              item(key = "ai_coach_clear", contentType = "clear") {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                ) {
                  TextButton(
                    onClick = { onEvent(AiAdvisorEvent.ClearChat) },
                    modifier = Modifier.testTag("ai_clear_chat_button"),
                  ) {
                    Text(stringResource(R.string.ai_coach_clear))
                  }
                }
              }

              items(
                items = uiState.chatMessages,
                key = { it.id },
                contentType = { "chat_msg" },
              ) { message ->
                ChatMessageBubble(message = message)
              }
            }

            uiState.chatError?.let { errorMsg ->
              item(key = "ai_chat_error", contentType = "error") {
                ErrorBannerCard(
                  message = errorMsg,
                  onDismiss = { onEvent(AiAdvisorEvent.DismissErrors) },
                )
              }
            }
          }

          AiAdvisorTab.HISTORY -> {
            uiState.historyError?.let { errorMsg ->
              item(key = "ai_hist_error", contentType = "error") {
                ErrorBannerCard(
                  message = errorMsg,
                  onDismiss = { onEvent(AiAdvisorEvent.DismissErrors) },
                )
              }
            }

            if (uiState.savedDiagnoses.isEmpty()) {
              item(key = "ai_hist_empty", contentType = "empty") {
                BotanicalCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.CloudDone,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(24.dp),
                    )
                    Text(
                      text = stringResource(R.string.ai_history_empty),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            } else {
              items(
                items = uiState.savedDiagnoses,
                key = { it.id },
                contentType = { "saved_diagnosis" },
              ) { record ->
                SavedAiDiagnosisCard(
                  record = record,
                  onDelete = { onEvent(AiAdvisorEvent.DeleteSavedDiagnosis(record.id)) },
                )
              }
            }
          }
        }

        item(key = "ai_bottom_spacer") {
          Spacer(modifier = Modifier.height(16.dp))
        }
      }

      // Sticky Coach Composer Bar when on Coach tab
      if (uiState.selectedTab == AiAdvisorTab.COACH) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = uiState.chatInput,
            onValueChange = { onEvent(AiAdvisorEvent.UpdateChatInput(it)) },
            placeholder = {
              Text(
                text = stringResource(R.string.ai_coach_placeholder),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            singleLine = true,
            enabled = uiState.featureEnabled && !uiState.isStreamingChat,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = colors.innerTileSurface,
              unfocusedContainerColor = colors.innerTileSurface,
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("ai_coach_input"),
          )
          IconButton(
            onClick = { onEvent(AiAdvisorEvent.SendChatPrompt()) },
            enabled = uiState.featureEnabled && !uiState.isStreamingChat && uiState.chatInput.isNotBlank(),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary)
              .testTag("ai_coach_send_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = stringResource(R.string.ai_coach_send_cd),
              tint = MaterialTheme.colorScheme.onPrimary,
            )
          }
        }
      }
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(16.dp),
    )
  }
}

@Composable
private fun ErrorBannerCard(
  message: String,
  onDismiss: () -> Unit,
) {
  BotanicalCard(
    cornerRadius = 20.dp,
    contentPadding = 14.dp,
    containerColor = MaterialTheme.colorScheme.errorContainer,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onDismiss) {
        Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
      }
    }
  }
}
