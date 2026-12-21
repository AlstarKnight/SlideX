package io.github.alstarknight.slidex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildInfoTest {

    @Test
    fun releaseAnswerOfGitHubIsRead() {
        val text = """{"tag_name":"latest","target_commitish":"431cb03a1b2c3d4e5f60718293a4b5c6d7e8f901","prerelease":true,"published_at":"2026-12-04T12:08:15Z","assets":[]}"""
        val release = parseLatestRelease(text)
        assertEquals("431cb03a1b2c3d4e5f60718293a4b5c6d7e8f901", release.commit)
        assertEquals("2026-12-04", release.publishedDay())
    }

    @Test(expected = IllegalArgumentException::class)
    fun anythingElseIsRejected() {
        parseLatestRelease("""{"message":"Not Found"}""")
    }

    @Test
    fun refusedRequestsSayWhy() {
        assertEquals("GitHub 暂时限制了查询（HTTP 403），过一小时再试", httpFailure(403))
        assertEquals("GitHub 上没有最新测试版（HTTP 404）", httpFailure(404))
        assertEquals("GitHub 回答 HTTP 502", httpFailure(502))
    }

    @Test
    fun theSameCommitIsNotANewBuild() {
        val release = LatestRelease("431cb03a1b2c3d4e5f60718293a4b5c6d7e8f901")
        assertFalse(isOtherBuild(release, "431cb03"))
        assertFalse(isOtherBuild(release, "431CB03"))
        assertTrue(isOtherBuild(release, "eb06904"))
        assertNull(release.publishedDay())
    }
}
