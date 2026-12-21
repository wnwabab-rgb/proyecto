package app.done.dynamic.features.home

/** What a Keep watching card shows in its 16:9 frame. */
sealed interface HomeStill {
    /** A 16:9 backdrop or episode still filling the frame cleanly. */
    data class Picture(val url: String) : HomeStill

    /** A vertical poster fallback — rendered fitted over a dark tinted backdrop so faces aren't cropped. */
    data class Poster(val url: String) : HomeStill

    /** A channel logo, fitted in the middle of the frame. */
    data class Logo(val url: String) : HomeStill

    data object None : HomeStill
}

/**
 * The still for a Keep watching card, best first: real horizontal backdrop / episode still
 * ([Picture]), else vertical poster ([Poster], rendered fitted instead of brutally cropped in 16:9),
 * else channel logo ([Logo]).
 */
fun homeStill(
    tmdbBackdrop: String?,
    providerBackdrop: String?,
    poster: String?,
    channelLogo: String?,
): HomeStill {
    fun String?.usable() = this?.takeIf { it.isNotBlank() }
    val p = poster.usable()
    val realTmdbBg = tmdbBackdrop.usable()?.takeIf { it != p }
    val realProvBg = providerBackdrop.usable()?.takeIf { it != p }
    return realTmdbBg?.let(HomeStill::Picture)
        ?: realProvBg?.let(HomeStill::Picture)
        ?: p?.let(HomeStill::Poster)
        ?: channelLogo.usable()?.let(HomeStill::Logo)
        ?: HomeStill.None
}
