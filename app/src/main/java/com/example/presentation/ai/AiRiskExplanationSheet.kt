package com.example.presentation.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AiInferenceSource
import com.example.domain.model.AiRiskExplanation
import com.example.presentation.common.BotanicalInnerTile
import com.example.presentation.common.StatusPillBadge
import com.example.presentation.common.TactileButtonTone
import com.example.presentation.common.TactilePillButton
import com.example.ui.theme.LocalTelemetryColors

@ImmutableSheetState
sealed interface RiskExplanationSheetState {
  data object Hidden : RiskExplanationSheetState
  data class Loading(
    val appName: String,
    val packageName: String,
    val riskLabel: String,
  ) : RiskExplanationSheetState

  data class Ready(
    val packageName: String,
    val result: AiRiskExplanation,
  ) : RiskExplanationSheetState

  data class Error(
    val appName: String,
    val packageName: String,
    val riskLabel: String,
    val message: String,
  ) : RiskExplanationSheetState
}

@Target(AnnotationTarget.CLASS)
private annotation class ImmutableSheetState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiRiskExplanationSheet(
  state: RiskExplanationSheetState,
  onDismiss: () -> Unit,
  onRetry: () -> Unit,
  onOpenAppSettings: (String) -> Unit,
) {
  if (state is RiskExplanationSheetState.Hidden) return

  val colors = LocalTelemetryColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  val titleApp = when (state) {
    is RiskExplanationSheetState.Loading -> state.appName
    is RiskExplanationSheetState.Ready -> state.result.appName
    is RiskExplanationSheetState.Error -> state.appName
    RiskExplanationSheetState.Hidden -> ""
  }
  val riskBadge = when (state) {
    is RiskExplanationSheetState.Loading -> state.riskLabel
    is RiskExplanationSheetState.Ready -> state.result.riskLevelLabel
    is RiskExplanationSheetState.Error -> state.riskLabel
    RiskExplanationSheetState.Hidden -> ""
  }
  val packageName = when (state) {
    is RiskExplanationSheetState.Loading -> state.packageName
    is RiskExplanationSheetState.Ready -> state.packageName
    is RiskExplanationSheetState.Error -> state.packageName
    RiskExplanationSheetState.Hidden -> ""
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.cardSurface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp)
        .testTag("ai_risk_explanation_sheet"),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.primaryFixed),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = stringResource(R.string.ai_sparkle_cd),
            tint = colors.onPrimaryFixed,
            modifier = Modifier.size(22.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.ai_explain_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = titleApp,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (riskBadge.isNotBlank()) {
          StatusPillBadge(
            text = riskBadge,
            containerColor = colors.tertiaryFixed,
            contentColor = colors.onTertiaryFixed,
            showDot = true,
          )
        }
      }

      when (state) {
        is RiskExplanationSheetState.Loading -> {
          BotanicalInnerTile(cornerRadius = 18.dp, contentPadding = 18.dp) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.5.dp,
              )
              Text(
                text = stringResource(R.string.ai_explain_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        is RiskExplanationSheetState.Error -> {
          BotanicalInnerTile(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            cornerRadius = 18.dp,
            contentPadding = 14.dp,
          ) {
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
          TactilePillButton(
            text = stringResource(R.string.ai_retry),
            icon = Icons.Filled.Refresh,
            tone = TactileButtonTone.PRIMARY,
            compact = true,
            onClick = onRetry,
            modifier = Modifier.testTag("ai_explain_retry_button"),
          )
        }

        is RiskExplanationSheetState.Ready -> {
          val isOnDevice = state.result.inferenceSource == AiInferenceSource.ON_DEVICE_NANO
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            StatusPillBadge(
              text = state.result.inferenceSource.shortLabel,
              containerColor = if (isOnDevice) colors.primaryFixed else colors.secondaryFixed,
              contentColor = if (isOnDevice) colors.onPrimaryFixed else colors.onSecondaryFixed,
              showDot = true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Sanitized summary only",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          BotanicalInnerTile(cornerRadius = 18.dp, contentPadding = 14.dp) {
            Text(
              text = state.result.explanation,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        RiskExplanationSheetState.Hidden -> Unit
      }

      if (packageName.isNotBlank()) {
        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenAppSettings(packageName)
          },
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("ai_explain_open_settings_button"),
        ) {
          Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.audit_open_app_settings))
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}
