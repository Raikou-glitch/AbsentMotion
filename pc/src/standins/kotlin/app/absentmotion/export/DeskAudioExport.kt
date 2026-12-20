package app.absentmotion.export

import app.absentmotion.R
import app.absentmotion.i18n.txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.FileDescriptor

internal fun wavFits(frames: Long, channels: Int, bits: Int): Boolean = frames * channels * (bits / 8) <= 0xFFFFFFFFL - 36

internal suspend fun exportAudio(s: ExportSettings, totalUs: Long, mix: AudioMix, out: FileDescriptor, checkStorage: () -> Unit = {}, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
    val rate = audioRate(s)
    val channels = s.audio.channels
    val totalFrames = totalUs * rate / 1_000_000
    val deep = s.audioFormat == AudioFormat.Wav24
    if (s.audioFormat == AudioFormat.Wav16 || deep) exportCheck(wavFits(totalFrames, channels, if (deep) 24 else 16)) { txt(R.string.export_error_wav_too_long) }
    val floats = deep && mix is FloatMix
    val result = exportTemp(s.audioFormat.ext)
    checkStorage()
    val log = exportTemp("log")
    val sink = app.absentmotion.media.MediaEngine.current.audioExport(s, rate, floats, result, log)
    val watcher = launch { try { awaitCancellation() } finally { sink.close() } }
    try {
        val stdin = sink.output.buffered(1 shl 16)
        val block = PcmBlock(rate, floats)
        var frame = 0L
        try {
            while (frame < totalFrames) {
                currentCoroutineContext().ensureActive()
                val next = minOf(totalFrames, frame + rate / 2)
                val from = frame * 1_000_000 / rate
                val to = next * 1_000_000 / rate
                val wanted = ((next - frame) * 2).toInt()
                if (floats) block.write(stdin, (mix as FloatMix).floats(from, to), wanted)
                else block.write(stdin, mix(from, to), wanted)
                frame = next
                tempExportSpace(result).requireStorage()
                progress(frame.toFloat() / totalFrames * 0.99f)
            }
            stdin.flush()
        } catch (e: java.io.IOException) {
            val problem = ExportError(txt(R.string.library_text_value, sink.problem()), e)
            throw storageFailure(problem) { tempExportSpace(result) } ?: problem
        }
        if (!runInterruptible { sink.finish() }) {
            val problem = ExportError(txt(R.string.library_text_value, sink.problem()))
            throw storageFailure(problem) { tempExportSpace(result) } ?: problem
        }
        if (!adoptExport(out, result)) copyInto(result, out)
    } finally {
        watcher.cancel()
        withContext(NonCancellable) { sink.close(); result.delete(); log.delete() }
    }
    progress(1f)
}
