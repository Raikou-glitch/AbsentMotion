package app.absentmotion.pc

import app.absentmotion.export.PcmBlock
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class PcmBlockTest {
    @Test fun shortFinalWritesPadWithSilenceAndNeverLeakPreviousAudio() {
        val out = ByteArrayOutputStream()
        val pcm = PcmBlock(4)
        pcm.write(out, shortArrayOf(1, 2, 3, 4), 4)
        pcm.write(out, shortArrayOf(256), 2)
        pcm.write(out, shortArrayOf(5, 6), 1)
        assertArrayEquals(byteArrayOf(1, 0, 2, 0, 3, 0, 4, 0, 0, 1, 0, 0, 5, 0), out.toByteArray())
        out.reset()
        val floats = PcmBlock(2, true)
        floats.write(out, floatArrayOf(1f), 2)
        assertArrayEquals(byteArrayOf(0, 0, -128, 63, 0, 0, 0, 0), out.toByteArray())
    }
}
