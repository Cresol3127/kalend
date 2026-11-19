package de.cresol.calendula

/**
 * A timed event's clipped interval on one calendar day, measured in minutes.
 */
internal data class TimedEventRange<T>(
    val value: T,
    val startMinute: Int,
    val endMinute: Int,
)

/**
 * A timed interval assigned to a horizontal lane within its overlap cluster.
 */
internal data class TimedEventPlacement<T>(
    val value: T,
    val startMinute: Int,
    val endMinute: Int,
    val lane: Int,
    val laneCount: Int,
)

/**
 * Assigns overlapping events to side-by-side lanes, reusing lanes when intervals
 * do not overlap. Equal endpoints touch without overlapping. Zero-duration
 * events receive a small visual interval so they remain visible on the grid.
 */
internal fun <T> layoutTimedEvents(ranges: List<TimedEventRange<T>>): List<TimedEventPlacement<T>> {
    val ordered =
        ranges
            .mapIndexedNotNull { index, range ->
                if (range.endMinute < range.startMinute) {
                    null
                } else {
                    val endMinute =
                        if (range.endMinute == range.startMinute) {
                            range.startMinute + MIN_INSTANT_EVENT_MINUTES
                        } else {
                            range.endMinute
                        }
                    IndexedTimedRange(index, range.copy(endMinute = endMinute))
                }
            }.sortedWith(
                compareBy<IndexedTimedRange<T>>({ it.range.startMinute }, { it.range.endMinute }, { it.index }),
            )

    val placements = ArrayList<TimedEventPlacement<T>>(ordered.size)
    var clusterStart = 0
    while (clusterStart < ordered.size) {
        var clusterEndMinute = ordered[clusterStart].range.endMinute
        var clusterEnd = clusterStart + 1
        while (clusterEnd < ordered.size && ordered[clusterEnd].range.startMinute < clusterEndMinute) {
            clusterEndMinute = maxOf(clusterEndMinute, ordered[clusterEnd].range.endMinute)
            clusterEnd++
        }

        val cluster = ordered.subList(clusterStart, clusterEnd)
        val laneEnds = mutableListOf<Int>()
        val assignedLanes = IntArray(cluster.size)
        cluster.forEachIndexed { index, indexedRange ->
            val range = indexedRange.range
            val reusableLane = laneEnds.indexOfFirst { it <= range.startMinute }
            val lane =
                if (reusableLane == -1) {
                    laneEnds.add(range.endMinute)
                    laneEnds.lastIndex
                } else {
                    laneEnds[reusableLane] = range.endMinute
                    reusableLane
                }
            assignedLanes[index] = lane
        }

        cluster.forEachIndexed { index, indexedRange ->
            val range = indexedRange.range
            placements +=
                TimedEventPlacement(
                    value = range.value,
                    startMinute = range.startMinute,
                    endMinute = range.endMinute,
                    lane = assignedLanes[index],
                    laneCount = laneEnds.size,
                )
        }
        clusterStart = clusterEnd
    }
    return placements
}

private data class IndexedTimedRange<T>(
    val index: Int,
    val range: TimedEventRange<T>,
)

private const val MIN_INSTANT_EVENT_MINUTES = 15
