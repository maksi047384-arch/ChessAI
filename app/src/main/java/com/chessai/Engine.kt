package com.chessai
import android.content.Context

data class Line(val score: String, val pv: List<String>)

class Engine(context: Context) {
    private val proc = ProcessBuilder(context.applicationInfo.nativeLibraryDir + "/libstockfish.so")
        .redirectErrorStream(true).start()
    private val out = proc.outputStream.bufferedWriter()
    private val input = proc.inputStream.bufferedReader()
    private fun send(s: String) { out.write(s + "\n"); out.flush() }
    private fun read() = input.readLine() ?: error("Stockfish остановился")

    init {
        send("uci"); while (read() != "uciok") Unit
        send("setoption name MultiPV value 3")
    }

    @Synchronized
    fun analyze(fen: String, ms: Int): List<Line> {
        send("position fen $fen"); send("isready"); while (read() != "readyok") Unit
        send("go movetime $ms")
        val lines = sortedMapOf<Int, Line>()
        val sign = if (" w " in fen) 1 else -1
        while (true) {
            val s = read()
            if (s.startsWith("bestmove")) break
            val t = s.split(" ")
            if ("pv" !in t || "score" !in t) continue
            val k = t.indexOf("score"); val v = t[k + 2].toInt() * sign
            val score = if (t[k + 1] == "mate") "мат в ${kotlin.math.abs(v)} (${if (v * 1 > 0) "белые" else "чёрные"})"
                else "%+.2f".format(v / 100.0)
            val n = if ("multipv" in t) t[t.indexOf("multipv") + 1].toInt() else 1
            lines[n] = Line(score, t.drop(t.indexOf("pv") + 1))
        }
        return lines.values.toList()
    }
}
