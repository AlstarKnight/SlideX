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

/** "<40 hex> <ref name>" at the end of a ref line; the first line has the server's capabilities after a NUL. */
private val refLine = Regex("([0-9a-f]{40}) (\\S+?)(?=[\\n\\u0000])")
private val pullRef = Regex("refs/pull/(\\d+)/(?:merge|head)")

/** What the update check found, compared with the build that is running. */
sealed interface UpdateState {
    /** The running build is the test build, or a build of main's newest commit. */
    data object Latest : UpdateState

    /** The test build is another build of main, and the running one is not main's newest commit. */
    data class Newer(val commit: String) : UpdateState

    /**
     * The running build came from pull request [number] (installed from that PR's Actions run). Since only
     * main publishes the test build, which of the two is newer cannot be told; [commit] is the test build's.
     */
    data class FromPullRequest(val number: Int, val commit: String) : UpdateState

    /** GitHub holds no test build right now (CI is replacing it, or none was ever published). */
    data object NoTestBuild : UpdateState
}

/**
 * Compares the build with [ownCommit] (its short hash) with the test build in git's ref list. A different
 * commit alone does not make the test build newer: a build of main's newest commit is at least as new
 * (its own test build may still be publishing), and a pull request's build may be newer or older.
 */
fun updateState(refs: String, ownCommit: String): UpdateState {
    val latest = latestTagCommit(refs) ?: return UpdateState.NoTestBuild
    fun mine(commit: String) = commit.startsWith(ownCommit, ignoreCase = true)
    if (mine(latest)) return UpdateState.Latest
    val lines = refLine.findAll(refs).map { it.groupValues[1] to it.groupValues[2] }.toList()
    if (lines.any { (commit, name) -> name == "refs/heads/main" && mine(commit) }) return UpdateState.Latest
    val pull = lines.firstNotNullOfOrNull { (commit, name) ->
        pullRef.matchEntire(name)?.takeIf { mine(commit) }?.groupValues?.get(1)?.toInt()
    }
    return if (pull != null) UpdateState.FromPullRequest(pull, latest) else UpdateState.Newer(latest)
}

/** Why GitHub's answer could not be used, in words for the About page. */
fun httpFailure(code: Int): String = when (code) {
    403, 429 -> "GitHub 暂时限制了查询（HTTP $code），过一小时再试"
    404 -> "找不到 SlideX 的仓库（HTTP 404）"
    else -> "GitHub 回答 HTTP $code"
}

/**
 * Reads git's ref list from GitHub. Blocks. A failure carries a short reason for the About page (no
 * network, a refused request), so a failed check never looks like an empty one.
 */
fun fetchRefs(): Result<String> {
    val connection = URI.create(REFS_URL).toURL().openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("User-Agent", "SlideX/${BuildConfig.VERSION_NAME}")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) return Result.failure(IOException(httpFailure(code)))
        Result.success(connection.inputStream.use { it.readBytes().decodeToString() })
    } catch (e: IOException) {
        Result.failure(IOException("网络出错：${e.javaClass.simpleName}${e.message?.let { "，$it" }.orEmpty()}", e))
    } finally {
        connection.disconnect()
    }
}
