package io.github.alstarknight.slidex

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** The commit a local build carries (see app/build.gradle.kts); such a build does not check for updates. */
const val LOCAL_COMMIT = "local"

/** Which build this is, for the About page and the crash log: "0.1.0 (57) · abc1234". */
fun buildLabel(): String = "${BuildConfig.VERSION_NAME} · ${BuildConfig.COMMIT}"

/** The fixed download link of the newest test build (the same one the README gives). */
const val LATEST_APK_URL = "https://github.com/AlstarKnight/SlideX/releases/download/latest/SlideX.apk"

private const val LATEST_RELEASE_API = "https://api.github.com/repos/AlstarKnight/SlideX/releases/tags/latest"
private const val TIMEOUT_MILLIS = 8000

/**
 * The "latest" pre-release that CI replaces after every build (roadmap 17). CI creates it with
 * `--target <commit>`, so [commit] is the full commit hash of the build it holds.
 */
@Serializable
data class LatestRelease(
    @SerialName("target_commitish") val commit: String,
    @SerialName("published_at") val publishedAt: String? = null,
)

private val releaseJson = Json { ignoreUnknownKeys = true }

/** Reads GitHub's answer; throws [IllegalArgumentException] when it is not a release. */
fun parseLatestRelease(text: String): LatestRelease = releaseJson.decodeFromString<LatestRelease>(text)

/** Whether [release] holds a different build from the one with [ownCommit] (its short hash). */
fun isOtherBuild(release: LatestRelease, ownCommit: String): Boolean =
    !release.commit.startsWith(ownCommit, ignoreCase = true)

/** The day the release was published, "2026-12-21"; null when GitHub gave none. */
fun LatestRelease.publishedDay(): String? = publishedAt?.take(10)?.takeIf { it.length == 10 }

/** Why GitHub's answer could not be used, in words for the About page. */
fun httpFailure(code: Int): String = when (code) {
    403, 429 -> "GitHub 暂时限制了查询（HTTP $code），过一小时再试"
    404 -> "GitHub 上没有最新测试版（HTTP 404）"
    else -> "GitHub 回答 HTTP $code"
}

/**
 * Asks GitHub which build the "latest" pre-release holds. Blocks. A failure carries a short reason for
 * the About page (no network, a refused or rate-limited request, an answer that cannot be read), so a
 * failed check never looks like an empty one.
 */
fun fetchLatestRelease(): Result<LatestRelease> {
    val connection = URI.create(LATEST_RELEASE_API).toURL().openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        // GitHub's API refuses requests without a User-Agent.
        connection.setRequestProperty("User-Agent", "SlideX/${BuildConfig.VERSION_NAME}")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) return Result.failure(IOException(httpFailure(code)))
        Result.success(parseLatestRelease(connection.inputStream.use { it.readBytes().decodeToString() }))
    } catch (e: IOException) {
        Result.failure(IOException("网络出错：${e.javaClass.simpleName}${e.message?.let { "，$it" }.orEmpty()}", e))
    } catch (e: IllegalArgumentException) {
        Result.failure(IOException("看不懂 GitHub 的回答", e))
    } finally {
        connection.disconnect()
    }
}
