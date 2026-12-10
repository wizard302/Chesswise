package io.github.wizard302.chesswise.core.puzzles

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** A Glicko-2 rating: the rating, how uncertain it is, and how erratic the player's results are. */
data class Glicko(
    val rating: Double = 1500.0,
    val deviation: Double = Glicko2.MAX_DEVIATION,
    val volatility: Double = Glicko2.DEFAULT_VOLATILITY,
) {
    /** Too few results yet for the rating to mean much; shown with a question mark, as on Lichess. */
    val provisional: Boolean get() = deviation >= Glicko2.PROVISIONAL_DEVIATION
}

/** One game in a rating period: the opponent's rating and deviation, and the score (1, ½ or 0). */
data class GlickoResult(val opponentRating: Double, val opponentDeviation: Double, val score: Double)

/**
 * The Glicko-2 rating system (Mark Glickman, "Example of the Glicko-2 system", 2022), with the
 * bounds and constants Lichess uses for players: deviation 45–500, volatility 0.09 to start,
 * τ = 0.75, and 0.21436 rating periods per day for the deviation to grow back with time away.
 */
object Glicko2 {
    const val DEFAULT_VOLATILITY = 0.09
    const val MIN_DEVIATION = 45.0
    const val MAX_DEVIATION = 500.0
    const val PROVISIONAL_DEVIATION = 110.0
    const val TAU = 0.75
    const val RATING_PERIODS_PER_DAY = 0.21436

    private const val SCALE = 173.7178
    private const val EPSILON = 0.000001

    /** The rating after the [results] of one rating period. */
    fun update(player: Glicko, results: List<GlickoResult>, tau: Double = TAU): Glicko {
        val mu = (player.rating - 1500) / SCALE
        val phi = player.deviation / SCALE
        if (results.isEmpty()) return player.copy(deviation = bounded(sqrt(phi * phi + player.volatility * player.volatility) * SCALE))

        var vInverse = 0.0
        var sum = 0.0
        for (result in results) {
            val muJ = (result.opponentRating - 1500) / SCALE
            val g = g(result.opponentDeviation / SCALE)
            val e = 1 / (1 + exp(-g * (mu - muJ)))
            vInverse += g * g * e * (1 - e)
            sum += g * (result.score - e)
        }
        val v = 1 / vInverse
        val delta = v * sum

        val sigma = newVolatility(phi, player.volatility, v, delta, tau)
        val phiStar = sqrt(phi * phi + sigma * sigma)
        val newPhi = 1 / sqrt(1 / (phiStar * phiStar) + 1 / v)
        val newMu = mu + newPhi * newPhi * sum
        return Glicko(newMu * SCALE + 1500, bounded(newPhi * SCALE), sigma)
    }

    /** The rating after one game. */
    fun update(player: Glicko, opponentRating: Double, opponentDeviation: Double, score: Double): Glicko =
        update(player, listOf(GlickoResult(opponentRating, opponentDeviation, score)))

    /** The rating after [days] without games: the rating stays, the deviation grows. */
    fun afterAbsence(player: Glicko, days: Double): Glicko {
        if (days <= 0) return player
        val phi = player.deviation / SCALE
        val periods = days * RATING_PERIODS_PER_DAY
        val grown = sqrt(phi * phi + periods * player.volatility * player.volatility) * SCALE
        return player.copy(deviation = bounded(grown))
    }

    private fun bounded(deviation: Double) = deviation.coerceIn(MIN_DEVIATION, MAX_DEVIATION)

    private fun g(phi: Double) = 1 / sqrt(1 + 3 * phi * phi / (PI * PI))

    /** Step 5 of the paper: the new volatility, by the Illinois algorithm. */
    private fun newVolatility(phi: Double, sigma: Double, v: Double, delta: Double, tau: Double): Double {
        val a = ln(sigma * sigma)
        fun f(x: Double): Double {
            val ex = exp(x)
            val d = phi * phi + v + ex
            return ex * (delta * delta - phi * phi - v - ex) / (2 * d * d) - (x - a) / (tau * tau)
        }
        var bigA = a
        var bigB: Double
        if (delta * delta > phi * phi + v) {
            bigB = ln(delta * delta - phi * phi - v)
        } else {
            var k = 1
            while (f(a - k * tau) < 0) k++
            bigB = a - k * tau
        }
        var fA = f(bigA)
        var fB = f(bigB)
        var steps = 0
        while (abs(bigB - bigA) > EPSILON && steps++ < 100) {
            val bigC = bigA + (bigA - bigB) * fA / (fB - fA)
            val fC = f(bigC)
            if (fC * fB <= 0) {
                bigA = bigB
                fA = fB
            } else {
                fA /= 2
            }
            bigB = bigC
            fB = fC
        }
        return exp(bigA / 2)
    }
}
