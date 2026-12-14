package com.abu3lhassan.daydan.prayer

/** How the beads are counted. */
sealed class TasbihMode {
    /** Rounds of a fixed number (33, 34, 100). */
    data class Single(val target: Int) : TasbihMode()
    /** No limit. */
    object Free : TasbihMode()
    /** Tasbih al-Zahra: 34, then 33, then 33. */
    object Zahra : TasbihMode()
}

/** What the last tap did, so the screen can answer with the right feel. */
enum class TasbihStep { None, Tick, RoundDone, PhraseDone, AllDone }

/** The tasbih's state. Every change returns a new value. Pure. */
data class Tasbih(
    val mode: TasbihMode,
    val count: Int = 0,
    /** Zahra only: 0, 1 or 2. */
    val phrase: Int = 0,
    val rounds: Int = 0,
    val total: Int = 0,
    val lastStep: TasbihStep = TasbihStep.None,
) {
    val limit: Int get() = when (val m = mode) {
        is TasbihMode.Single -> m.target
        TasbihMode.Free -> 0
        TasbihMode.Zahra -> ZAHRA[phrase].second
    }

    fun tap(): Tasbih = when (val m = mode) {
        TasbihMode.Free -> copy(count = count + 1, total = total + 1, lastStep = TasbihStep.Tick)
        is TasbihMode.Single -> {
            val c = if (count >= m.target) 1 else count + 1
            if (c == m.target) copy(count = c, rounds = rounds + 1, total = total + 1, lastStep = TasbihStep.RoundDone)
            else copy(count = c, total = if (count >= m.target) 1 + total else total + 1, lastStep = TasbihStep.Tick)
        }
        TasbihMode.Zahra -> {
            // a finished set starts over on the next tap
            val fresh = if (phrase == ZAHRA.lastIndex && count >= limit) copy(phrase = 0, count = 0, total = 0) else this
            val c = fresh.count + 1
            when {
                c < fresh.limit -> fresh.copy(count = c, total = fresh.total + 1, lastStep = TasbihStep.Tick)
                fresh.phrase < ZAHRA.lastIndex -> fresh.copy(phrase = fresh.phrase + 1, count = 0, total = fresh.total + 1, lastStep = TasbihStep.PhraseDone)
                else -> fresh.copy(count = c, rounds = fresh.rounds + 1, total = fresh.total + 1, lastStep = TasbihStep.AllDone)
            }
        }
    }

    /** One bead back, for a tap that slipped. */
    fun undo(): Tasbih = when {
        count > 0 -> {
            val roundBack = mode is TasbihMode.Single && count == limit && rounds > 0
            copy(count = count - 1, total = (total - 1).coerceAtLeast(0), rounds = if (roundBack) rounds - 1 else rounds, lastStep = TasbihStep.None)
        }
        mode == TasbihMode.Zahra && phrase > 0 ->
            copy(phrase = phrase - 1, count = ZAHRA[phrase - 1].second - 1, total = (total - 1).coerceAtLeast(0), lastStep = TasbihStep.None)
        else -> copy(lastStep = TasbihStep.None)
    }

    fun reset(): Tasbih = Tasbih(mode)

    fun encode(): String {
        val m = when (val x = mode) { is TasbihMode.Single -> "s${x.target}"; TasbihMode.Free -> "f"; TasbihMode.Zahra -> "z" }
        return "$m|$count|$phrase|$rounds|$total"
    }

    companion object {
        /** Takbir 34, tahmid 33, tasbih 33. */
        val ZAHRA = listOf("اللهُ أكبر" to 34, "الحمدُ لله" to 33, "سبحانَ الله" to 33)
        val ZAHRA_EN = listOf("Allahu akbar", "Alhamdulillah", "Subhanallah")

        fun decode(s: String?): Tasbih = runCatching {
            val p = s!!.split('|')
            val mode = when {
                p[0] == "f" -> TasbihMode.Free
                p[0] == "z" -> TasbihMode.Zahra
                p[0].startsWith("s") -> TasbihMode.Single(p[0].drop(1).toInt().also { require(it in 1..1000) })
                else -> error("mode")
            }
            val phrase = p[2].toInt().coerceIn(0, ZAHRA.lastIndex)
            Tasbih(mode, p[1].toInt().coerceAtLeast(0), phrase, p[3].toInt().coerceAtLeast(0), p[4].toInt().coerceAtLeast(0))
        }.getOrDefault(Tasbih(TasbihMode.Single(33)))
    }
}
