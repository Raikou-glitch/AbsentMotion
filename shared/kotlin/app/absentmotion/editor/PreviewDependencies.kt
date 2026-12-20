package app.absentmotion.editor

import app.absentmotion.model.Layer
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.effects
import app.absentmotion.model.isMask
import app.absentmotion.model.leansOnBelow

internal fun previewOrder(last: Int, playhead: Int, run: Int = 1): Sequence<Int> {
    val end = last.coerceAtLeast(0)
    val at = playhead.coerceIn(0, end)
    val step = run.coerceAtLeast(1)
    return sequence {
        var ahead = at
        var behind = at - 1
        while (ahead < end || behind >= 0) {
            val stop = ahead + minOf(end - ahead, step.coerceAtMost(Int.MAX_VALUE / 2) * 2)
            while (ahead < stop) yield(++ahead)
            if (behind >= 0) {
                val from = maxOf(0, behind - step + 1)
                for (frame in from..behind) yield(frame)
                behind = from - 1
            }
        }
    }
}

private fun sameVisual(a: XmlNode?, b: XmlNode?): Boolean {
    if (a === b) return true
    if (a == null || b == null || a.name != b.name || a.text != b.text || a.children.size != b.children.size) return false
    if (a.attrs !== b.attrs) {
        for ((key, value) in a.attrs) if (key != "label" && key != "lock" && b[key] != value) return false
        for (key in b.attrs.keys) if (key != "label" && key != "lock" && key !in a.attrs) return false
    }
    return a.children.indices.all { sameVisual(a.children[it], b.children[it]) }
}

private fun Scene.visualLayers(): List<Layer> = layers.filter { it.kind != "audio" }

private fun Scene.visualHeader(): XmlNode = node.copy(
    attrs = node.attrs - setOf("title", "modifiedTime", "totalTime", "createdTime"),
    children = node.children.filter { it.name !in Scene.LAYER_TAGS && it.name != "bookmark" },
)

private fun Layer.drivesEverything(): Boolean = kind == "camera" || kind == "light"

private fun XmlNode.addReferences(id: String, users: HashMap<String, MutableSet<String>>) {
    fun add(ref: String) {
        users.getOrPut(ref) { mutableSetOf() } += id
    }
    fun walk(node: XmlNode) {
        node["parent"]?.takeIf { it != "0" }?.let(::add)
        node["pathLayer"]?.takeIf { it != "0" }?.let(::add)
        if (node.name == "valueLink") node["layer"]?.let(::add)
        node.children.forEach(::walk)
    }
    walk(this)
}

private fun XmlNode.enqueueInnerIds(queue: ArrayDeque<String>) {
    for (child in children) {
        if (child.name in Scene.LAYER_TAGS) child["id"]?.let(queue::addLast)
        child.enqueueInnerIds(queue)
    }
}

private fun XmlNode.followsBeats(): Boolean = children.any { c ->
    c.name == "effect" && c["hidden"] != "true" && (c["id"] == "absent.particles" || c["id"]?.startsWith("absent.beat") == true) || c.followsBeats()
}

private val Layer.readsBelow: Boolean
    get() = leansOnBelow || effects.any { it["hidden"] != "true" && it["id"] == "absent.displacementmap" }

private fun Scene.addBelowUsers(users: HashMap<String, MutableSet<String>>) {
    val list = layers
    for ((i, layer) in list.withIndex()) {
        if (!layer.readsBelow) continue
        var j = i - 1
        while (j >= 0) {
            users.getOrPut(list[j].id.toString()) { mutableSetOf() } += layer.id.toString()
            if (list[j].kind != "audio" && !list.isMask(j)) break
            j--
        }
    }
}

internal fun previewDirtyRanges(before: Scene, after: Scene): List<IntRange> {
    val whole = listOf(0..maxOf(before.lastFrame, after.lastFrame))
    if (before.visualHeader() != after.visualHeader()) return whole
    if (before.bookmarks != after.bookmarks && (before.node.followsBeats() || after.node.followsBeats())) return whole
    val old = before.visualLayers()
    val next = after.visualLayers()
    if (old.size == next.size && old.indices.all { sameVisual(old[it].node, next[it].node) }) return emptyList()
    val oldIds = old.map { it.id }
    val newIds = next.map { it.id }
    if (oldIds != newIds) {
        val oldSet = oldIds.toHashSet()
        val newSet = newIds.toHashSet()
        if (oldIds.filter { it in newSet } != newIds.filter { it in oldSet }) return whole
    }
    val previous = old.associateBy { it.id.toString() }
    val current = next.associateBy { it.id.toString() }
    val users = HashMap<String, MutableSet<String>>()
    for (layer in old) layer.node.addReferences(layer.id.toString(), users)
    for (layer in next) {
        val id = layer.id.toString()
        if (previous[id]?.node !== layer.node) layer.node.addReferences(id, users)
    }
    before.addBelowUsers(users)
    after.addBelowUsers(users)
    val dirty = (previous.keys + current.keys).filter { !sameVisual(previous[it]?.node, current[it]?.node) }.toMutableSet()
    val queue = ArrayDeque<String>()
    for (id in dirty) {
        queue.addLast(id)
        previous[id]?.node?.enqueueInnerIds(queue)
        current[id]?.node?.enqueueInnerIds(queue)
    }
    while (queue.isNotEmpty()) users[queue.removeFirst()]?.forEach { if (dirty.add(it)) queue.addLast(it) }
    if (dirty.any { id -> listOfNotNull(previous[id], current[id]).any { it.drivesEverything() } }) return whole
    val last = maxOf(before.lastFrame, after.lastFrame)
    if (last < 0) return emptyList()
    return dirty.flatMap { id ->
        listOfNotNull(previous[id]?.let { before to it }, current[id]?.let { after to it }).map { (scene, layer) ->
            (scene.frameAt(layer.startTime) - 1).coerceIn(0, last)..(scene.frameAt(layer.endTime) + 1).coerceIn(0, last)
        }
    }
}
