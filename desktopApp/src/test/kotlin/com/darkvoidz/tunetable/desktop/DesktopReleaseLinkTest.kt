package com.darkvoidz.tunetable.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopReleaseLinkTest {
    @Test fun musicPlaylistLink() =
        assertEquals("VLPLabc123", youTubeReleaseId("https://music.youtube.com/playlist?list=PLabc123&si=x"))

    @Test fun youTubePlaylistWithoutScheme() =
        assertEquals("VLPLabc123", youTubeReleaseId("www.youtube.com/playlist?list=PLabc123"))

    @Test fun albumBrowseLink() =
        assertEquals("MPREb_xyz", youTubeReleaseId("https://music.youtube.com/browse/MPREb_xyz"))

    @Test fun songLinkIsNotARelease() =
        assertNull(youTubeReleaseId("https://music.youtube.com/watch?v=abcdefghijk&list=RDAMVM"))

    @Test fun artistAndOtherSitesAreNot() {
        assertNull(youTubeReleaseId("https://music.youtube.com/channel/UCabc"))
        assertNull(youTubeReleaseId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(youTubeReleaseId("not a link"))
    }
}
