package io.github.alstarknight.slidex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuildInfoTest {

    // The start of git's ref list as github.com serves it (pkt-lines; the first ref line carries capabilities after a NUL).
    private val refs = "001e# service=git-upload-pack\n0000" +
        "0159431cb03437e0611269bd62255ccabd3558e9d192 HEAD\u0000multi_ack thin-pack symref=HEAD:refs/heads/main\n" +
        "003d431cb03437e0611269bd62255ccabd3558e9d192 refs/heads/main\n" +
        "003fdd9414b9163b70c5124ba1ec5e4235d562cbd74f refs/pull/9/merge\n" +
        "0047aaaabbbbccccddddeeeeffff0000111122223333 refs/tags/latest-old\n" +
        "003edd9414b9163b70c5124ba1ec5e4235d562cbd74f refs/tags/latest\n" +
        "0000"

    @Test
    fun latestTagIsReadFromTheRefList() {
        assertEquals("dd9414b9163b70c5124ba1ec5e4235d562cbd74f", latestTagCommit(refs))
    }

    @Test
    fun anAnnotatedTagGivesItsCommit() {
        val annotated = "003e1111111111111111111111111111111111111111 refs/tags/latest\n" +
            "00412222222222222222222222222222222222222222 refs/tags/latest^{}\n"
        assertEquals("2222222222222222222222222222222222222222", latestTagCommit(annotated))
    }

    @Test
    fun noLatestTagGivesNull() {
        assertNull(latestTagCommit("003d431cb03437e0611269bd62255ccabd3558e9d192 refs/heads/main\n0000"))
    }

    @Test
    fun refusedRequestsSayWhy() {
        assertEquals("GitHub 暂时限制了查询（HTTP 403），过一小时再试", httpFailure(403))
        assertEquals("找不到 SlideX 的仓库（HTTP 404）", httpFailure(404))
        assertEquals("GitHub 回答 HTTP 502", httpFailure(502))
    }

    @Test
    fun theTestBuildItselfIsLatest() {
        assertEquals(UpdateState.Latest, updateState(refs, "dd9414b"))
        assertEquals(UpdateState.Latest, updateState(refs, "DD9414B"))
    }

    @Test
    fun aBuildOfMainsNewestCommitIsLatestWhileItsTestBuildIsPublishing() {
        assertEquals(UpdateState.Latest, updateState(refs, "431cb03"))
    }

    @Test
    fun anOlderBuildOfMainIsOfferedTheTestBuild() {
        assertEquals(
            UpdateState.Newer("dd9414b9163b70c5124ba1ec5e4235d562cbd74f"),
            updateState(refs, "eb06904"),
        )
    }

    @Test
    fun aPullRequestBuildIsNotCalledOlder() {
        val withPull = refs.removeSuffix("0000") + "003e7777777777777777777777777777777777777777 refs/pull/12/merge\n0000"
        assertEquals(
            UpdateState.FromPullRequest(12, "dd9414b9163b70c5124ba1ec5e4235d562cbd74f"),
            updateState(withPull, "7777777"),
        )
    }

    @Test
    fun noTestBuildIsSaidSo() {
        assertEquals(UpdateState.NoTestBuild, updateState("003d431cb03437e0611269bd62255ccabd3558e9d192 refs/heads/main\n0000", "431cb03"))
    }
}
