package com.kuontech.hyperpodsext

internal enum class Outcome(val message: String) {
    ADDED("3620 added"), PRESENT("3620 present"), INVALID("Model tables rejected")
}

internal object AirPods5 {
    const val TYPE = "3620"
    const val NAME = "AirPods 5"

    /** Only the standard category may own this product. Never alias 1B20. */
    fun classify(all: Int, standard: Int, pro: Int, max: Int) = when {
        pro != 0 || max != 0 || all !in 0..1 || standard !in 0..1 -> Outcome.INVALID
        all == 1 && standard == 1 -> Outcome.PRESENT
        else -> Outcome.ADDED
    }
}
