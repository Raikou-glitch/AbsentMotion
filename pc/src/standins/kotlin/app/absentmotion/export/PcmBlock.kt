package app.absentmotion.export

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class PcmBlock(capacity: Int, floats: Boolean = false) {
    private val stride = if (floats) 4 else 2
    private val bytes = ByteBuffer.allocate(capacity * stride).order(ByteOrder.LITTLE_ENDIAN)
    private val shorts = if (floats) null else bytes.asShortBuffer()
    private val samples = if (floats) bytes.asFloatBuffer() else null

    fun write(out: OutputStream, input: ShortArray, wanted: Int) {
        val count = minOf(input.size, wanted)
        checkNotNull(shorts).apply { clear(); put(input, 0, count) }
        send(out, count, wanted)
    }

    fun write(out: OutputStream, input: FloatArray, wanted: Int) {
        val count = minOf(input.size, wanted)
        checkNotNull(samples).apply { clear(); put(input, 0, count) }
        send(out, count, wanted)
    }

    private fun send(out: OutputStream, count: Int, wanted: Int) {
        if (count < wanted) bytes.array().fill(0, count * stride, wanted * stride)
        out.write(bytes.array(), 0, wanted * stride)
    }
}
