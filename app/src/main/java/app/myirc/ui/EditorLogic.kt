package app.myirc.ui

import app.myirc.data.NetworkConfig
import kotlin.random.Random

private val NickRegex = Regex("""[A-Za-z\[\]\\`_^{|}][A-Za-z0-9\[\]\\`_^{|}-]*""")

/** @return an error message, or null if the config can be saved. */
fun validateNetwork(c: NetworkConfig): String? = when {
    c.host.isBlank() || c.host.any { it.isWhitespace() } -> "Enter a valid server address"
    c.port !in 1..65535 -> "Port must be between 1 and 65535"
    c.nick.isBlank() -> "Enter a nickname"
    !NickRegex.matches(c.nick) -> "Nickname contains invalid characters or starts with a digit"
    c.altNick.isNotBlank() && !NickRegex.matches(c.altNick) -> "Alternative nickname is invalid"
    else -> null
}

fun parseChannels(s: String): List<String> =
    s.split(',', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        .map { if (it[0] in "#&+!") it else "#$it" }
        .distinctBy { it.lowercase() }

fun parseLines(s: String): List<String> =
    s.lines().map { it.trim().removePrefix("/") }.filter { it.isNotEmpty() }

fun randomNick(): String = "guest" + Random.nextInt(1000, 9999)
