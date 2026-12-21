package io.github.alstarknight.slidex

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** The commit a local build carries (see app/build.gradle.kts); such a build does not check for updates. */
const val LOCAL_COMMIT = "local"

/** Which build this is, for the About page and the crash log: "0.1.0 (57) · abc1234". */
fun buildLabel(): String = "${BuildConfig.VERSION_NAME} · ${BuildConfig.COMMIT}"

/** The fixed download link of the newest test build (the same one the README gives). */
const val LATEST_APK_URL = "https://github.com/AlstarKnight/SlideX/releases/download/latest/SlideX.apk"

/**
 * git's list of the repository's refs. CI creates the "latest" pre-release with `--target <commit>`, so its
 * tag points at the commit of the build it holds (roadmap 17). This is read instead of GitHub's REST API,
 * which allows only 60 requests an hour per network address without signing in, and a phone on mobile
 * data or a VPN shares its address with many others.
 */
private const val REFS_URL = "https://github.com/AlstarKnight/SlideX.git/info/refs?service=git-upload-pack"
private const val TIMEOUT_MILLIS = 8000

/** "<40 hex> refs/tags/latest", optionally followed by ^{}, at the end of a ref line. */
private val latestTag = Regex("([0-9a-f]{40}) refs/tags/latest(\\^\\{\\})?(?=[\\n\\u0000])")

/** The commit the "latest" tag points at in git's ref list; null when there is no such tag. */
fun latestTagCommit(refs: String): String? {
    val found = latestTag.findAll(refs).toList()
    // An annotated tag is listed twice; the line ending in ^{} names the commit itself.
    return (found.firstOrNull { it.groupValues[2].isNotEmpty() } ?: found.firstOrNull())?.groupValues?.get(1)
}

/** Whether [latestCommit] is a different build from the one with [ownCommit] (its short hash). */
fun isOtherBuild(latestCommit: String, ownCommit: String): Boolean =
    !latestCommit.startsWith(ownCommit, ignoreCase = true)

/** Why GitHub's answer could not be used, in words for the About page. */
fun httpFailure(code: Int): String = when (code) {
    403, 429 -> "GitHub 暂时限制了查询（HTTP $code），过一小时再试"
    404 -> "找不到 SlideX 的仓库（HTTP 404）"
    else -> "GitHub 回答 HTTP $code"
}

/**
 * Asks GitHub which commit the "latest" pre-release holds. Blocks. A failure carries a short reason for
 * the About page (no network, a refused request, no test build yet), so a failed check never looks like
 * an empty one.
 */
fun fetchLatestCommit(): Result<String> {
    val connection = URI.create(REFS_URL).toURL().openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("User-Agent", "SlideX/${BuildConfig.VERSION_NAME}")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) return Result.failure(IOException(httpFailure(code)))
        val refs = connection.inputStream.use { it.readBytes().decodeToString() }
        latestTagCommit(refs)?.let { Result.success(it) }
            ?: Result.failure(IOException("GitHub 上还没有最新测试版"))
    } catch (e: IOException) {
        Result.failure(IOException("网络出错：${e.javaClass.simpleName}${e.message?.let { "，$it" }.orEmpty()}", e))
    } finally {
        connection.disconnect()
    }
}
