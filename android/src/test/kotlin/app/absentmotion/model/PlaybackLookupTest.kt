package app.absentmotion.model

import app.absentmotion.audio.AudioPeaks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.random.Random

class PlaybackLookupTest {
    @Test fun onlyVisibleKeysAreVisitedAndEqualDistancesPreferEarlierKeys() {
        val frames = (0..100_000 step 2).toList()
        var calls = 0
        val shown = mutableListOf<Int>()
        frames.forVisibleTimes(80_000f, 80_004f, { calls++; it.toFloat() }) { frame, _ -> shown.add(frame) }
        assertEquals(listOf(80_000, 80_002, 80_004), shown)
        check(calls < 30)
        assertEquals(10, frames.nearestFrame(11))
        assertNull(emptyList<Int>().nearestFrame(5))
    }

    @Test fun duplicateKeysUseTheFirstForSelectionAndTheLastForInterpolation() {
        val node = XmlNode("location").withKeyframes(listOf(
            Keyframe(0f, "0"), Keyframe(0.5f, "1"), Keyframe(0.5f, "3"), Keyframe(1f, "5")
        ))
        assertEquals(1, node.keyframeAt(0.5f..0.5f))
        assertEquals(-1, node.keyframeAt(0.51f..0.6f))
        assertEquals(3f, node.valueAt(0.5f)!!.toFloat(), 0f)
        assertEquals(4f, node.valueAt(0.75f)!!.toFloat(), 0f)
    }

    @Test fun changingScenesDoesNotReuseOldMediaOrBookmarks() {
        val media = List(12) { XmlNode("media", mapOf("uri" to "clip", "name" to it.toString())) }
        val scene = Scene(XmlNode("scene", children = media + XmlNode("bookmark", mapOf("t" to "300"))))
        assertSame(media.first(), scene.media("clip")?.node)
        assertSame(scene.bookmarks, scene.bookmarks)
        val edited = Scene(scene.node.copy(children = media.drop(1)))
        assertSame(media[1], edited.media("clip")?.node)
        assertEquals(emptyList<Int>(), edited.bookmarks)
        assertEquals(listOf(300), scene.bookmarks)
    }

    @Test fun waveformLevelsMatchEverySampleAtBlockEdges() {
        val data = Random(53).nextBytes(1027)
        val peaks = AudioPeaks(data)
        for (a in listOf(0, 1, 15, 16, 255, 256, 510, 1026)) {
            for (b in a..data.lastIndex step 7) {
                val expected = (a..b).maxOf { data[it].toInt() and 255 } / 255f
                assertEquals(expected, peaks.peak(a * 10.0, b * 10.0), 0f)
            }
        }
    }

    @Test fun speedRampRoundTripsAcrossManySegments() {
        val map = XmlNode("speedMap").withKeyframes(List(250) {
            Keyframe(it * 1_000_000f, if (it % 2 == 0) "1" else "2")
        })
        val timing = VideoTiming(Layer(XmlNode("audio", mapOf("inTime" to "12"), listOf(map))))
        for (i in -2..300) assertEquals(i.toDouble(), timing.localMs(timing.mediaMs(i.toDouble())), 1e-7)
    }
}
