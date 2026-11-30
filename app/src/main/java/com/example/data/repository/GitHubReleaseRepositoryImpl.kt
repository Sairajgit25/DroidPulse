package com.example.data.repository

import com.example.domain.model.GitHubReleaseAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.GitHubRepoParser
import com.example.domain.repository.GitHubReleaseRepository
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class GitHubReleaseApiDto(
  @SerialName("tag_name") val tagName: String = "",
  val name: String? = null,
  val body: String? = null,
  @SerialName("html_url") val htmlUrl: String = "",
  @SerialName("published_at") val publishedAt: String? = null,
  val assets: List<GitHubReleaseAssetApiDto> = emptyList(),
)

@Serializable
private data class GitHubReleaseAssetApiDto(
  val name: String = "",
  val size: Long = 0L,
  @SerialName("browser_download_url") val browserDownloadUrl: String = "",
  @SerialName("download_count") val downloadCount: Int = 0,
)

@Singleton
class GitHubReleaseRepositoryImpl @Inject constructor() : GitHubReleaseRepository {
  private val json = Json { ignoreUnknownKeys = true }

  override suspend fun fetchLatestRelease(repoSlug: String): Result<GitHubReleaseInfo?> =
    withContext(Dispatchers.IO) {
      val normalized = GitHubRepoParser.parseGitHubRepoSlug(repoSlug)
        ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid GitHub repository as owner/repo."))

      val apiUrl = GitHubRepoParser.buildApiLatestReleaseUrl(normalized)
      var connection: HttpURLConnection? = null
      try {
        connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 8_000
          readTimeout = 8_000
          setRequestProperty("Accept", "application/vnd.github+json")
          setRequestProperty("User-Agent", "DroidPulse-Android")
        }

        val status = connection.responseCode
        if (status == HttpURLConnection.HTTP_NOT_FOUND) {
          return@withContext Result.success(null)
        }
        if (status !in 200..299) {
          return@withContext Result.failure(
            IOException("GitHub API returned HTTP $status. Check repository visibility or try opening Releases in your browser."),
          )
        }

        val rawBody = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val dto = json.decodeFromString<GitHubReleaseApiDto>(rawBody)
        val apkAssets = dto.assets
          .filter { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
              asset.browserDownloadUrl.startsWith("https://", ignoreCase = true)
          }
          .map { asset ->
            GitHubReleaseAsset(
              name = asset.name,
              sizeBytes = asset.size.coerceAtLeast(0L),
              downloadUrl = asset.browserDownloadUrl,
              downloadCount = asset.downloadCount.coerceAtLeast(0),
            )
          }

        val fallbackUrl = dto.htmlUrl.takeIf { it.startsWith("https://") }
          ?: GitHubRepoParser.buildLatestReleaseUrl(normalized)

        Result.success(
          GitHubReleaseInfo(
            tagName = dto.tagName.ifBlank { "latest" },
            title = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: dto.tagName.ifBlank { "Latest Release" },
            bodySummary = dto.body?.trim()?.take(320).orEmpty(),
            htmlUrl = fallbackUrl,
            publishedAt = dto.publishedAt?.take(10).orEmpty(),
            apkAssets = apkAssets,
          ),
        )
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        Result.failure(e)
      } finally {
        connection?.disconnect()
      }
    }
}
