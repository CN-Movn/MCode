package com.yugahashimoto.andcode.ui.theme

import androidx.compose.ui.graphics.Color

data class SyntaxTheme(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
)

val OneDarkSyntax =
    SyntaxTheme(
        keyword = Color(0xFFC678DD),
        string = Color(0xFF98C379),
        comment = Color(0xFF5C6370),
        number = Color(0xFFD19A66),
    )

val MonokaiSyntax =
    SyntaxTheme(
        keyword = Color(0xFFF92672),
        string = Color(0xFFE6DB74),
        comment = Color(0xFF75715E),
        number = Color(0xFFAE81FF),
    )

val GitHubDarkSyntax =
    SyntaxTheme(
        keyword = Color(0xFFFF7B72),
        string = Color(0xFFA5D6FF),
        comment = Color(0xFF8B949E),
        number = Color(0xFF79C0FF),
    )

val SolarizedDarkSyntax =
    SyntaxTheme(
        keyword = Color(0xFF859900),
        string = Color(0xFF2AA198),
        comment = Color(0xFF586E75),
        number = Color(0xFFD33682),
    )

val syntaxThemes =
    mapOf(
        "one-dark" to OneDarkSyntax,
        "monokai" to MonokaiSyntax,
        "github-dark" to GitHubDarkSyntax,
        "solarized-dark" to SolarizedDarkSyntax,
    )

fun syntaxThemeFor(key: String?): SyntaxTheme = syntaxThemes[key] ?: OneDarkSyntax
