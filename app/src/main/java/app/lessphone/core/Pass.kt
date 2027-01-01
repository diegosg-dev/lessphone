package app.lessphone.core

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** What can be bought. The [id] is the product in the Play Console and can never change there. Best first. */
enum class Plan(val id: String, val renews: Boolean) {
    Lifetime("lessphone_lifetime", false),
    Yearly("lessphone_yearly", true),
    Monthly("lessphone_monthly", true);

    companion object {
        fun of(id: String): Plan? = entries.firstOrNull { it.id == id }
    }
}

/** Whether limits hold: for a week after the first start, and with a plan. Home itself never asks for one. */
@Immutable
@Serializable
data class Pass(
    /** The first start, in wall-clock time. */
    val since: Long,
    /** What Google Play said last. Kept while it cannot be asked, so nobody loses a plan by being offline. */
    val owned: Set<Plan> = emptySet(),
) {
    /** The one that counts. A subscription can still be running beside a lifetime plan. */
    val plan: Plan? get() = owned.minByOrNull { it.ordinal }

    val freeUntil: Long get() = since + FREE_DAYS * DAY_MS

    fun holds(now: Long): Boolean = plan != null || now < freeUntil

    /** Days that are still free, with the one that has begun. Zero once they are over. */
    fun daysLeft(now: Long): Int = ((freeUntil - now + DAY_MS - 1) / DAY_MS).coerceIn(0, FREE_DAYS.toLong()).toInt()

    companion object {
        const val FREE_DAYS = 7
        private const val DAY_MS = 24 * 60 * 60_000L
    }
}

/** What the plan page knows from Google Play. */
@Immutable
data class Offers(
    /** As Google Play writes them, by plan. */
    val prices: Map<Plan, String> = emptyMap(),
    val state: State = State.Asking,
    /** A payment that Google Play has not confirmed yet, such as cash in a shop. */
    val pending: Boolean = false,
    /** The last attempt to pay ended with an error. */
    val failed: Boolean = false,
) {
    enum class State { Asking, Ready, Unreachable }
}
