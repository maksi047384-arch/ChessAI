package com.chessai
import kotlin.math.abs

const val START = "rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR"
fun sq(i: Int) = "${'a' + i % 8}${8 - i / 8}"
fun idx(s: String) = (8 - (s[1] - '0')) * 8 + (s[0] - 'a')

fun fen(b: String, white: Boolean): String {
    val rows = b.chunked(8).joinToString("/") { r -> Regex("\\.+").replace(r) { it.value.length.toString() } }
    var c = ""
    if (b[60] == 'K') { if (b[63] == 'R') c += "K"; if (b[56] == 'R') c += "Q" }
    if (b[4] == 'k') { if (b[7] == 'r') c += "k"; if (b[0] == 'r') c += "q" }
    return "$rows ${if (white) "w" else "b"} ${c.ifEmpty { "-" }} - 0 1"
}

fun attacks(b: String, from: Int, to: Int): Boolean {
    val p = b[from]; val dx = to % 8 - from % 8; val dy = to / 8 - from / 8
    val ax = abs(dx); val ay = abs(dy)
    if (from == to) return false
    fun clear(): Boolean {
        val step = Integer.signum(dy) * 8 + Integer.signum(dx)
        var i = from + step
        while (i != to) { if (b[i] != '.') return false; i += step }
        return true
    }
    return when (p.lowercaseChar()) {
        'p' -> ax == 1 && dy == if (p.isUpperCase()) -1 else 1
        'n' -> ax * ay == 2
        'k' -> ax <= 1 && ay <= 1
        'b' -> ax == ay && clear()
        'r' -> (dx == 0 || dy == 0) && clear()
        'q' -> (ax == ay || dx == 0 || dy == 0) && clear()
        else -> false
    }
}

fun inCheck(b: String, white: Boolean): Boolean {
    val k = b.indexOf(if (white) 'K' else 'k')
    return (0..63).any { b[it] != '.' && b[it].isUpperCase() != white && attacks(b, it, k) }
}

fun move(b: String, m: String): String {
    val a = b.toCharArray(); val f = idx(m.take(2)); val t = idx(m.substring(2, 4))
    var p = a[f]
    if (p.lowercaseChar() == 'p' && f % 8 != t % 8 && a[t] == '.') a[f / 8 * 8 + t % 8] = '.'
    if (p.lowercaseChar() == 'k' && abs(t - f) == 2) {
        val rf = if (t > f) f + 3 else f - 4
        a[(f + t) / 2] = a[rf]; a[rf] = '.'
    }
    if (m.length == 5) p = if (p.isUpperCase()) m[4].uppercaseChar() else m[4]
    a[t] = p; a[f] = '.'
    return String(a)
}

fun explain(b: String, m: String, white: Boolean): String {
    val f = idx(m.take(2)); val t = idx(m.substring(2, 4)); val p = b[f].lowercaseChar()
    val names = mapOf('p' to "пешка", 'n' to "конь", 'b' to "слон", 'r' to "ладья", 'q' to "ферзь", 'k' to "король")
    val why = mutableListOf<String>()
    val after = move(b, m)
    if (b[t] != '.') why += "берёт фигуру (${names[b[t].lowercaseChar()]})"
    if (inCheck(after, !white)) why += "объявляет шах"
    if (p == 'k' && abs(t - f) == 2) why += "рокировка убирает короля в безопасность"
    if (m.length == 5) why += "превращает пешку"
    if (t in listOf(27, 28, 35, 36)) why += "занимает центр"
    if (p in "nb" && f / 8 == if (white) 7 else 0) why += "развивает фигуру"
    val hit = (0..63).filter { after[it] in (if (white) "qr" else "QR") && attacks(after, t, it) }
    if (hit.isNotEmpty()) why += "нападает на ${hit.joinToString { sq(it) }}"
    return "${names[p]} ${sq(f)} → ${sq(t)}: " +
        why.ifEmpty { listOf("по расчёту движка даёт лучшую позицию в дальнейшем варианте") }.joinToString(", ")
}
