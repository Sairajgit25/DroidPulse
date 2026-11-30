package com.example.presentation.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.domain.model.GitHubReleaseAsset
import com.example.domain.model.GitHubReleaseCheckState
import com.example.domain.model.GitHubRepoParser
import com.example.domain.model.LicenseType
import com.example.domain.model.OpenSourceLibrary
import com.example.presentation.common.BotanicalCard
import com.example.presentation.common.BotanicalGradientHeroCard
import com.example.presentation.common.BotanicalInnerTile
import com.example.presentation.common.Formatters
import com.example.presentation.common.StatusPillBadge
import com.example.presentation.common.TactileButtonTone
import com.example.presentation.common.TactilePillButton
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.MonoMetricSmall

@Composable
fun AboutLicensesScreen(
  initialTabIndex: Int = 0,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: AboutLicensesViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val colors = LocalTelemetryColors.current

  LaunchedEffect(initialTabIndex) {
    viewModel.applyInitialTab(initialTabIndex)
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("about_licenses_list"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item(key = "about_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = onNavigateBack,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("about_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.about_back_cd),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.about_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = stringResource(R.string.about_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    item(key = "about_tabs") {
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = uiState.activeTab == AboutTab.GITHUB_APK,
          onClick = { viewModel.selectTab(AboutTab.GITHUB_APK) },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("about_tab_github_apk"),
          icon = {
            Icon(
              imageVector = Icons.Filled.Download,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
        ) {
          Text(stringResource(R.string.about_tab_github_apk), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SegmentedButton(
          selected = uiState.activeTab == AboutTab.OPEN_SOURCE_LICENSES,
          onClick = { viewModel.selectTab(AboutTab.OPEN_SOURCE_LICENSES) },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("about_tab_licenses"),
          icon = {
            Icon(
              imageVector = Icons.Filled.Gavel,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
        ) {
          Text(stringResource(R.string.about_tab_licenses), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }

    if (uiState.activeTab == AboutTab.GITHUB_APK) {
      item(key = "github_build_hero") {
        BotanicalGradientHeroCard(modifier = Modifier.testTag("about_github_apk_content")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.primaryFixed),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Android,
                contentDescription = stringResource(R.string.github_apk_icon_cd),
                tint = colors.onPrimaryFixed,
                modifier = Modifier.size(26.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = stringResource(R.string.github_apk_hero_title),
                  style = MaterialTheme.typography.titleMedium,
                  modifier = Modifier.weight(1f, fill = false),
                )
                StatusPillBadge(
                  text = "v${BuildConfig.VERSION_NAME}",
                  containerColor = colors.primaryFixed,
                  contentColor = colors.onPrimaryFixed,
                  showDot = true,
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = "Build #${BuildConfig.VERSION_CODE} · ${BuildConfig.APPLICATION_ID}",
                style = MonoMetricSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            BotanicalInnerTile(
              modifier = Modifier.weight(1f),
              cornerRadius = 14.dp,
              contentPadding = 10.dp,
            ) {
              Text("Min SDK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text("API 26 (Android 8.0+)", style = MonoMetricSmall, fontWeight = FontWeight.Bold)
            }
            BotanicalInnerTile(
              modifier = Modifier.weight(1f),
              cornerRadius = 14.dp,
              contentPadding = 10.dp,
            ) {
              Text("Device SDK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text("API ${Build.VERSION.SDK_INT} (${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"})", style = MonoMetricSmall, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      item(key = "github_apk_download_card") {
        val activeSlug = uiState.effectiveRepoSlug
        val latestUrl = activeSlug?.let { GitHubRepoParser.buildLatestReleaseUrl(it) }
        val allReleasesUrl = activeSlug?.let { GitHubRepoParser.buildReleasesUrl(it) }

        BotanicalCard(
          modifier = Modifier.testTag("github_apk_download_card"),
          cornerRadius = 24.dp,
          contentPadding = 16.dp,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Code,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.github_apk_repo_section_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.github_apk_repo_section_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))

          OutlinedTextField(
            value = uiState.repoInput,
            onValueChange = viewModel::onRepoInputChange,
            label = { Text(stringResource(R.string.github_repo_input_label)) },
            placeholder = { Text(stringResource(R.string.github_repo_input_placeholder)) },
            singleLine = true,
            isError = uiState.repoInputError != null,
            supportingText = {
              val errorText = uiState.repoInputError
              if (errorText != null) {
                Text(errorText, color = MaterialTheme.colorScheme.error)
              } else if (activeSlug != null) {
                Text("Target: https://github.com/$activeSlug/releases")
              } else {
                Text(stringResource(R.string.github_repo_input_helper))
              }
            },
            trailingIcon = {
              if (uiState.repoInput.isNotEmpty()) {
                IconButton(
                  onClick = viewModel::clearRepoSlug,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.github_repo_clear_cd),
                  )
                }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("github_repo_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = viewModel::saveRepoAndCheck,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("github_repo_save_button"),
            ) {
              Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.github_repo_save_cta), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
              onClick = viewModel::checkLatestRelease,
              enabled = activeSlug != null && uiState.releaseCheckState !is GitHubReleaseCheckState.Loading,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("github_check_release_button"),
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.github_check_release_cta), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          when (val releaseState = uiState.releaseCheckState) {
            GitHubReleaseCheckState.Idle -> Unit
            GitHubReleaseCheckState.Loading -> {
              BotanicalInnerTile(cornerRadius = 14.dp, contentPadding = 12.dp) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                  Text(
                    text = "Checking GitHub Releases for ${activeSlug.orEmpty()}…",
                    style = MaterialTheme.typography.bodySmall,
                  )
                }
              }
              Spacer(modifier = Modifier.height(12.dp))
            }
            is GitHubReleaseCheckState.NotPublishedYet -> {
              BotanicalInnerTile(
                containerColor = colors.tertiaryFixed,
                cornerRadius = 14.dp,
                contentPadding = 12.dp,
              ) {
                Text(
                  text = "No GitHub Release published yet for ${releaseState.repoSlug}.",
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.onTertiaryFixed,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "Publish a release tag on GitHub and attach your signed app-release.apk asset, or open the Releases page below.",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.onTertiaryFixed,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
            }
            is GitHubReleaseCheckState.Error -> {
              BotanicalInnerTile(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                cornerRadius = 14.dp,
                contentPadding = 12.dp,
              ) {
                Text(
                  text = releaseState.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
            }
            is GitHubReleaseCheckState.Loaded -> {
              val release = releaseState.release
              BotanicalInnerTile(
                containerColor = colors.primaryFixed.copy(alpha = 0.45f),
                cornerRadius = 16.dp,
                contentPadding = 12.dp,
                modifier = Modifier.testTag("github_release_loaded_card"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = release.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onPrimaryFixed,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  StatusPillBadge(
                    text = release.tagName,
                    containerColor = colors.cardSurface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    showDot = true,
                  )
                }
                if (release.publishedAt.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = "Published ${release.publishedAt}",
                    style = MonoMetricSmall,
                    color = colors.onPrimaryFixed,
                  )
                }
                if (release.bodySummary.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = release.bodySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onPrimaryFixed,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (release.apkAssets.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(8.dp))
                  release.apkAssets.forEach { asset ->
                    ApkAssetRow(
                      asset = asset,
                      onOpenInBrowser = { openExternalUrl(context, asset.downloadUrl) },
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                  }
                } else {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Release found, though no .apk binary asset was attached yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onPrimaryFixed,
                  )
                }
              }
              Spacer(modifier = Modifier.height(12.dp))
            }
          }

          val primaryDownloadUrl = when (val st = uiState.releaseCheckState) {
            is GitHubReleaseCheckState.Loaded -> st.release.apkAssets.firstOrNull()?.downloadUrl ?: st.release.htmlUrl
            else -> latestUrl
          }

          TactilePillButton(
            text = stringResource(R.string.github_download_apk_cta),
            icon = Icons.Filled.Download,
            tone = TactileButtonTone.PRIMARY,
            enabled = primaryDownloadUrl != null,
            onClick = {
              primaryDownloadUrl?.let { openExternalUrl(context, it) }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("github_download_apk_button"),
          )

          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { allReleasesUrl?.let { openExternalUrl(context, it) } },
              enabled = allReleasesUrl != null,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("github_open_releases_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.github_all_releases_cta), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
              onClick = {
                val urlToCopy = primaryDownloadUrl ?: allReleasesUrl
                if (urlToCopy != null) {
                  copyUrlToClipboard(context, urlToCopy)
                }
              },
              enabled = allReleasesUrl != null,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("github_copy_url_button"),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.github_copy_url_cta), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }

      item(key = "github_apk_policy_note") {
        BotanicalCard(
          containerColor = colors.innerTileSurface,
          cornerRadius = 22.dp,
          contentPadding = 14.dp,
        ) {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Security,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.github_apk_security_title),
                style = MaterialTheme.typography.titleSmall,
              )
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                text = stringResource(R.string.github_apk_security_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    } else {
      item(key = "licenses_summary_card") {
        BotanicalGradientHeroCard(modifier = Modifier.testTag("about_licenses_content")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.secondaryFixed),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Gavel,
                contentDescription = stringResource(R.string.licenses_icon_cd),
                tint = colors.cobalt,
                modifier = Modifier.size(24.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.licenses_hero_title),
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = "${uiState.allLibraries.size} verified libraries & bundled typefaces",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatusPillBadge(
              text = "${uiState.apacheCount} Apache 2.0",
              containerColor = colors.primaryFixed,
              contentColor = colors.onPrimaryFixed,
              showDot = false,
            )
            StatusPillBadge(
              text = "${uiState.oflCount} SIL OFL 1.1",
              containerColor = colors.secondaryFixed,
              contentColor = colors.onSecondaryFixed,
              showDot = false,
            )
            StatusPillBadge(
              text = "${uiState.otherCount} MIT/EPL",
              containerColor = colors.tertiaryFixed,
              contentColor = colors.onTertiaryFixed,
              showDot = false,
            )
          }
        }
      }

      item(key = "licenses_search_and_filters") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = uiState.licenseSearchQuery,
            onValueChange = viewModel::onLicenseSearchChange,
            placeholder = { Text(stringResource(R.string.licenses_search_placeholder)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
              if (uiState.licenseSearchQuery.isNotEmpty()) {
                IconButton(
                  onClick = { viewModel.onLicenseSearchChange("") },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.licenses_clear_search_cd),
                  )
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("licenses_search_input"),
          )

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            LicenseFilter.entries.forEach { filter ->
              val selected = uiState.selectedFilter == filter
              FilterChip(
                selected = selected,
                onClick = { viewModel.selectLicenseFilter(filter) },
                label = { Text(filter.label) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = colors.primaryFixed,
                  selectedLabelColor = colors.onPrimaryFixed,
                ),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("license_filter_${filter.name.lowercase()}"),
              )
            }
          }
        }
      }

      if (uiState.filteredLibraries.isEmpty()) {
        item(key = "licenses_empty") {
          BotanicalCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = stringResource(R.string.licenses_empty_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(
          items = uiState.filteredLibraries,
          key = { it.id },
        ) { library ->
          LicenseLibraryCard(
            library = library,
            onClick = { viewModel.openLibraryDetail(library) },
          )
        }
      }
    }
  }

  uiState.selectedLibrary?.let { library ->
    LicenseDetailDialog(
      library = library,
      onOpenProjectUrl = { openExternalUrl(context, library.projectUrl) },
      onDismiss = viewModel::dismissLibraryDetail,
    )
  }
}

@Composable
private fun ApkAssetRow(
  asset: GitHubReleaseAsset,
  onOpenInBrowser: () -> Unit,
) {
  val colors = LocalTelemetryColors.current
  BotanicalCard(
    containerColor = colors.cardSurface,
    cornerRadius = 14.dp,
    contentPadding = 10.dp,
    onClick = onOpenInBrowser,
    modifier = Modifier.testTag("github_apk_asset_${asset.name}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = asset.name,
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${Formatters.formatBytes(asset.sizeBytes)} · ${asset.downloadCount} downloads",
          style = MonoMetricSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
        contentDescription = "Open APK asset on GitHub",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun LicenseLibraryCard(
  library: OpenSourceLibrary,
  onClick: () -> Unit,
) {
  val colors = LocalTelemetryColors.current
  val (pillBg, pillFg) = when (library.licenseType) {
    LicenseType.APACHE_2_0 -> colors.primaryFixed.copy(alpha = 0.7f) to colors.onPrimaryFixed
    LicenseType.OFL_1_1 -> colors.secondaryFixed to colors.onSecondaryFixed
    LicenseType.MIT, LicenseType.EPL_1_0 -> colors.tertiaryFixed to colors.onTertiaryFixed
  }

  BotanicalCard(
    cornerRadius = 22.dp,
    contentPadding = 14.dp,
    onClick = onClick,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .testTag("license_item_${library.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = library.name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = library.author,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      StatusPillBadge(
        text = library.licenseType.shortLabel,
        containerColor = pillBg,
        contentColor = pillFg,
        showDot = false,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    BotanicalInnerTile(cornerRadius = 12.dp, contentPadding = 10.dp) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = library.artifact,
          style = MonoMetricSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = library.version,
          style = MonoMetricSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    if (library.isDevOrTestOnly) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Test / Verification Dependency",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun LicenseDetailDialog(
  library: OpenSourceLibrary,
  onOpenProjectUrl: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("license_detail_dialog"),
    title = {
      Column {
        Text(
          text = library.name,
          style = MaterialTheme.typography.titleLarge,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${library.licenseType.fullTitle} (${library.licenseType.spdxId})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = library.copyrightNotice,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Artifact: ${library.artifact} (${library.version})",
          style = MonoMetricSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider()
        Text(
          text = library.licenseType.summaryText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("license_detail_close_button"),
      ) {
        Text("Close")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onOpenProjectUrl,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("license_detail_project_button"),
      ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Project Site")
      }
    },
  )
}

private fun openExternalUrl(context: Context, url: String) {
  val parsed = Uri.parse(url)
  val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  runCatching { context.startActivity(intent) }
    .onFailure {
      Toast.makeText(context, "No browser app found to open link.", Toast.LENGTH_SHORT).show()
    }
}

private fun copyUrlToClipboard(context: Context, url: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  clipboard?.setPrimaryClip(ClipData.newPlainText("GitHub Release URL", url))
  Toast.makeText(context, "GitHub release URL copied.", Toast.LENGTH_SHORT).show()
}
