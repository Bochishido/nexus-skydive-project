package com.bochishido.nexus.skydive.character

/** Names proposed by the NEXUS companion; the user chooses the final identity. */
object CompanionIdentity {
    const val DEFAULT_NAME = "NEXUS"

    val nameOptions = listOf(
        "Airi",
        "Yuna",
        "Mira",
        "Lumi",
        "Sora",
        "Hikari",
    )

    fun isValidName(value: String): Boolean = value in nameOptions
}
