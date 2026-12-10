package com.brewingbytes.gemmory.policy

/**
 * When the "Halfway there" break may open during play (1.1.2, ad-placements.md; founder: "max 1/2 per sheet"). The gem
 * that takes a sheet across 50% asks first; when that shows nothing, the gem across 75% asks again. One break per visit.
 */
object HalfwayBreak {
    /** The milestones, in percent of the sheet's gems. */
    val MILESTONES = listOf(50, 75)

    /**
     * The milestone a move from [before] to [after] placed gems crossed, of [total]; the higher one when a tool's batch
     * crossed both. Null when none was crossed, or the move finished the sheet (the completion takes over).
     */
    fun crossed(before: Int, after: Int, total: Int): Int? {
        if (total <= 0 || after >= total || after <= before) return null
        return MILESTONES.lastOrNull { m -> before.toLong() * 100 < m.toLong() * total && after.toLong() * 100 >= m.toLong() * total }
    }
}
