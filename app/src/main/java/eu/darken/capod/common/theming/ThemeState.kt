package eu.darken.capod.common.theming

data class ThemeState(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val style: ThemeStyle = ThemeStyle.DEFAULT,
    val color: ThemeColor = ThemeColor.BLUE,
) {
    /** The theme in effect: without Pro the default theme. The stored choice stays. */
    fun inEffect(isPro: Boolean): ThemeState = if (isPro) this else ThemeState()
}
