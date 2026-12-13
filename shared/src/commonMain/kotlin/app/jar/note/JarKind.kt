package app.jar.note

/** Mirrors the jar_kinds seed in the database. */
enum class JarKind(
    val key: String,
    val allowsPhoto: Boolean = false,
    val allowsLink: Boolean = false,
    val allowsPlace: Boolean = false,
    val maxBody: Int = 2000,
) {
    Beauty("beauty", allowsPhoto = true),
    Worries("worries"),
    Firsts("firsts", allowsPhoto = true),
    Lessons("lessons"),
    Letters("letters", maxBody = 10000),
    Songs("songs", allowsLink = true),
    Places("places", allowsPhoto = true, allowsPlace = true),
    OutOfContext("out_of_context"),
}

enum class Visibility(val key: String) {
    Private("private"), Circle("circle"), Duo("duo");

    val isShared get() = this != Private
}
