package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class LicenseType(
  val shortLabel: String,
  val fullTitle: String,
  val spdxId: String,
  val summaryText: String,
) {
  APACHE_2_0(
    shortLabel = "Apache 2.0",
    fullTitle = "Apache License, Version 2.0",
    spdxId = "Apache-2.0",
    summaryText = "Licensed under the Apache License, Version 2.0 (the \"License\"); you may not use this file except in compliance with the License. Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an \"AS IS\" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the specific language governing permissions and limitations under the License.",
  ),
  OFL_1_1(
    shortLabel = "SIL OFL 1.1",
    fullTitle = "SIL Open Font License 1.1",
    spdxId = "OFL-1.1",
    summaryText = "This Font Software is licensed under the SIL Open Font License, Version 1.1. The fonts may be used, studied, modified, and redistributed freely so long as they are not sold by themselves and derivative fonts retain the Reserved Font Name rules.",
  ),
  MIT(
    shortLabel = "MIT",
    fullTitle = "The MIT License",
    spdxId = "MIT",
    summaryText = "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files, to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, subject to preserving the copyright notice and permission notice.",
  ),
  EPL_1_0(
    shortLabel = "EPL 1.0",
    fullTitle = "Eclipse Public License 1.0",
    spdxId = "EPL-1.0",
    summaryText = "Licensed under the Eclipse Public License v1.0. Contributions and modifications distributed in source or object form remain subject to the terms of the Eclipse Public License.",
  ),
}

@Immutable
data class OpenSourceLibrary(
  val id: String,
  val name: String,
  val author: String,
  val version: String,
  val artifact: String,
  val licenseType: LicenseType,
  val copyrightNotice: String,
  val projectUrl: String,
  val isDevOrTestOnly: Boolean = false,
)

@Immutable
data class GitHubReleaseAsset(
  val name: String,
  val sizeBytes: Long,
  val downloadUrl: String,
  val downloadCount: Int,
)

@Immutable
data class GitHubReleaseInfo(
  val tagName: String,
  val title: String,
  val bodySummary: String,
  val htmlUrl: String,
  val publishedAt: String,
  val apkAssets: List<GitHubReleaseAsset>,
)

sealed interface GitHubReleaseCheckState {
  data object Idle : GitHubReleaseCheckState
  data object Loading : GitHubReleaseCheckState
  data class Loaded(val release: GitHubReleaseInfo) : GitHubReleaseCheckState
  data class NotPublishedYet(val repoSlug: String) : GitHubReleaseCheckState
  data class Error(val message: String) : GitHubReleaseCheckState
}

object GitHubRepoParser {
  private val validOwnerRegex = Regex("^[A-Za-z0-9-]+$")
  private val validRepoRegex = Regex("^[A-Za-z0-9._-]+$")

  fun parseGitHubRepoSlug(rawInput: String): String? {
    val trimmed = rawInput.trim().trimEnd('/')
    if (trimmed.isBlank()) return null

    val path = if (trimmed.contains("://")) {
      val afterScheme = when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring("https://".length)
        trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring("http://".length)
        else -> return null
      }.removePrefix("www.")
      if (!afterScheme.startsWith("github.com/", ignoreCase = true)) {
        return null
      }
      afterScheme.substring("github.com/".length)
    } else {
      val noWww = trimmed.removePrefix("www.")
      if (noWww.startsWith("github.com/", ignoreCase = true)) {
        noWww.substring("github.com/".length)
      } else if (noWww.startsWith("github.com", ignoreCase = true)) {
        return null
      } else {
        trimmed
      }
    }

    val segments = path.split('/').filter { it.isNotBlank() }
    if (segments.size < 2) return null

    val owner = segments[0]
    val repo = segments[1].removeSuffix(".git")
    if (owner == "." || owner == ".." || repo == "." || repo == "..") return null
    if (!validOwnerRegex.matches(owner) || !validRepoRegex.matches(repo)) return null

    return "$owner/$repo"
  }

  fun buildRepoUrl(repoSlug: String): String = "https://github.com/$repoSlug"

  fun buildReleasesUrl(repoSlug: String): String = "https://github.com/$repoSlug/releases"

  fun buildLatestReleaseUrl(repoSlug: String): String = "https://github.com/$repoSlug/releases/latest"

  fun buildApiLatestReleaseUrl(repoSlug: String): String =
    "https://api.github.com/repos/$repoSlug/releases/latest"
}

object OpenSourceLicenseCatalog {
  val libraries: List<OpenSourceLibrary> = listOf(
    OpenSourceLibrary(
      id = "kotlin-stdlib",
      name = "Kotlin Standard Library & Coroutines",
      author = "JetBrains s.r.o.",
      version = "2.2.10 / 1.10.2",
      artifact = "org.jetbrains.kotlinx:kotlinx-coroutines-android",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2010–2025 JetBrains s.r.o. and Kotlin Programming Language contributors.",
      projectUrl = "https://kotlinlang.org/",
    ),
    OpenSourceLibrary(
      id = "kotlinx-serialization",
      name = "Kotlinx Serialization JSON",
      author = "JetBrains s.r.o.",
      version = "1.9.0",
      artifact = "org.jetbrains.kotlinx:kotlinx-serialization-json",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2017–2025 JetBrains s.r.o.",
      projectUrl = "https://github.com/Kotlin/kotlinx.serialization",
    ),
    OpenSourceLibrary(
      id = "jetpack-compose",
      name = "Jetpack Compose & Material 3",
      author = "The Android Open Source Project",
      version = "BOM 2025.06.00",
      artifact = "androidx.compose.material3:material3",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2019–2025 The Android Open Source Project.",
      projectUrl = "https://developer.android.com/jetpack/compose",
    ),
    OpenSourceLibrary(
      id = "androidx-core-lifecycle",
      name = "AndroidX Core, Activity & Lifecycle",
      author = "The Android Open Source Project",
      version = "1.18.0 / 1.10.1 / 2.8.7",
      artifact = "androidx.core:core-ktx · androidx.lifecycle:lifecycle-runtime-compose",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2018–2025 The Android Open Source Project.",
      projectUrl = "https://developer.android.com/jetpack/androidx",
    ),
    OpenSourceLibrary(
      id = "androidx-navigation",
      name = "AndroidX Navigation Compose",
      author = "The Android Open Source Project",
      version = "2.8.9",
      artifact = "androidx.navigation:navigation-compose",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2018–2025 The Android Open Source Project.",
      projectUrl = "https://developer.android.com/guide/navigation",
    ),
    OpenSourceLibrary(
      id = "androidx-room",
      name = "AndroidX Room Persistence",
      author = "The Android Open Source Project",
      version = "2.7.0",
      artifact = "androidx.room:room-runtime · room-ktx",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2017–2025 The Android Open Source Project.",
      projectUrl = "https://developer.android.com/training/data-storage/room",
    ),
    OpenSourceLibrary(
      id = "androidx-datastore",
      name = "AndroidX DataStore Preferences",
      author = "The Android Open Source Project",
      version = "1.1.7",
      artifact = "androidx.datastore:datastore-preferences",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2020–2025 The Android Open Source Project.",
      projectUrl = "https://developer.android.com/topic/libraries/architecture/datastore",
    ),
    OpenSourceLibrary(
      id = "androidx-work",
      name = "AndroidX WorkManager",
      author = "The Android Open Source Project",
      version = "2.10.4",
      artifact = "androidx.work:work-runtime-ktx",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2018–2025 The Android Open Source Project.",
      projectUrl = "https://developer.android.com/topic/libraries/architecture/workmanager",
    ),
    OpenSourceLibrary(
      id = "androidx-credentials",
      name = "AndroidX Credentials & Google Identity",
      author = "The Android Open Source Project & Google LLC",
      version = "1.5.0 / 1.1.1",
      artifact = "androidx.credentials:credentials · googleid",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2022–2025 The Android Open Source Project and Google LLC.",
      projectUrl = "https://developer.android.com/identity/sign-in/credential-manager",
    ),
    OpenSourceLibrary(
      id = "dagger-hilt",
      name = "Dagger Hilt & AndroidX Hilt",
      author = "Google LLC & The Android Open Source Project",
      version = "2.59.2 / 1.3.0",
      artifact = "com.google.dagger:hilt-android · androidx.hilt:hilt-work",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2012–2025 The Dagger Authors & Google LLC.",
      projectUrl = "https://dagger.dev/hilt/",
    ),
    OpenSourceLibrary(
      id = "firebase-android",
      name = "Firebase Android SDKs (Auth, Firestore, Config, App Check, AI Logic)",
      author = "Google LLC",
      version = "BoM 34.17.0",
      artifact = "com.google.firebase:firebase-bom · firebase-ai",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2016–2025 Google LLC.",
      projectUrl = "https://firebase.google.com/docs/android/setup",
    ),
    OpenSourceLibrary(
      id = "firebase-ai-ondevice",
      name = "Firebase AI On-Device (Gemini Nano)",
      author = "Google LLC",
      version = "16.0.0-beta04",
      artifact = "com.google.firebase:firebase-ai-ondevice",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2025 Google LLC.",
      projectUrl = "https://firebase.google.com/docs/ai-logic",
    ),
    OpenSourceLibrary(
      id = "vico-charts",
      name = "Vico Compose Material 3 Charts",
      author = "Patryk Goworowski & Patrick Michalik",
      version = "2.1.4",
      artifact = "com.patrykandpatrick.vico:compose-m3",
      licenseType = LicenseType.APACHE_2_0,
      copyrightNotice = "Copyright 2024–2025 Patryk Goworowski & Patrick Michalik.",
      projectUrl = "https://github.com/patrykandpatrick/vico",
    ),
    OpenSourceLibrary(
      id = "fonts-google",
      name = "Bricolage Grotesque, Plus Jakarta Sans, Space Grotesk, Inter & JetBrains Mono",
      author = "Google Fonts & JetBrains",
      version = "Bundled TTF",
      artifact = "res/font/*.ttf",
      licenseType = LicenseType.OFL_1_1,
      copyrightNotice = "Licensed under the SIL Open Font License, Version 1.1 by their respective font authors.",
      projectUrl = "https://fonts.google.com/",
    ),
    OpenSourceLibrary(
      id = "robolectric",
      name = "Robolectric",
      author = "Robolectric Contributors",
      version = "4.16.1",
      artifact = "org.robolectric:robolectric",
      licenseType = LicenseType.MIT,
      copyrightNotice = "Copyright 2010–2025 Pivotal Labs / Robolectric Contributors.",
      projectUrl = "https://robolectric.org/",
      isDevOrTestOnly = true,
    ),
    OpenSourceLibrary(
      id = "junit4",
      name = "JUnit 4",
      author = "JUnit Team",
      version = "4.13.2",
      artifact = "junit:junit",
      licenseType = LicenseType.EPL_1_0,
      copyrightNotice = "Copyright 2002–2021 JUnit.",
      projectUrl = "https://junit.org/junit4/",
      isDevOrTestOnly = true,
    ),
  )
}
