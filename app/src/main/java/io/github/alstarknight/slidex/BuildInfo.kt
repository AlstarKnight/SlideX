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

/** Asks GitHub which build the "latest" pre-release holds; null without network or when the answer cannot be read. Blocks. */
fun fetchLatestRelease(): LatestRelease? {
    val connection = URI.create(LATEST_RELEASE_API).toURL().openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
        parseLatestRelease(connection.inputStream.use { it.readBytes().decodeToString() })
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    } finally {
        connection.disconnect()
    }
}
