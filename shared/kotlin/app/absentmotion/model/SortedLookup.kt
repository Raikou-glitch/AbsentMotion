package app.absentmotion.model

internal inline fun <T> List<T>.partitionIndex(before: (T) -> Boolean): Int {
    var low = 0
    var high = size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (before(this[mid])) low = mid + 1 else high = mid
    }
    return low
}

internal inline fun List<Int>.forVisibleTimes(
    left: Float,
    right: Float,
    position: (Int) -> Float,
    draw: (Int, Float) -> Unit,
) {
    var index = if (size < 16) 0 else partitionIndex { position(it) < left }
    while (index < size) {
        val value = this[index++]
        val x = position(value)
        if (x > right) break
        if (x >= left) draw(value, x)
    }
}

internal fun List<Int>.nearestFrame(frame: Int): Int? {
    if (isEmpty()) return null
    val next = partitionIndex { it < frame }
    if (next == 0) return first()
    if (next == size) return last()
    return if (frame.toLong() - this[next - 1] <= this[next].toLong() - frame) this[next - 1] else this[next]
}
