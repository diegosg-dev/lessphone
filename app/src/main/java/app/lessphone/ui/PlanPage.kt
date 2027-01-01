package app.lessphone.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lessphone.R
import app.lessphone.core.Offers
import app.lessphone.core.Pass
import app.lessphone.core.Plan

@Composable
fun planName(plan: Plan) = stringResource(
    when (plan) {
        Plan.Lifetime -> R.string.plan_lifetime
        Plan.Yearly -> R.string.plan_yearly
        Plan.Monthly -> R.string.plan_monthly
    },
)

/** For the end of a line: the plan, or how much is left of the free week. */
@Composable
fun passValue(pass: Pass, now: Long): String {
    val left = pass.daysLeft(now)
    return pass.plan?.let { planName(it) } ?: if (left == 0) stringResource(R.string.none) else pluralStringResource(R.plurals.free_days_short, left, left)
}

/** What works now, what there is to choose, and how to stop paying. Google Play's own sheet asks for the money. */
@Composable
fun PlanPage(
    pass: Pass, offers: Offers, now: Long,
    onOpen: () -> Unit, onClose: () -> Unit, onBuy: (Plan) -> Unit, onAgain: () -> Unit, onManage: () -> Unit, onBack: () -> Unit,
) {
    DisposableEffect(Unit) {
        onOpen()
        onDispose(onClose)
    }
    ScrollPage(stringResource(R.string.plan), onBack) {
        val plan = pass.plan
        val left = pass.daysLeft(now)
        Label(
            when {
                plan == Plan.Lifetime -> stringResource(R.string.plan_has_lifetime)
                plan == Plan.Yearly -> stringResource(R.string.plan_has_yearly)
                plan == Plan.Monthly -> stringResource(R.string.plan_has_monthly)
                left > 0 -> pluralStringResource(R.plurals.free_days, left, left)
                else -> stringResource(R.string.free_over)
            },
            Modifier.padding(horizontal = Grid.edge).padding(top = 14.dp), size = Type.title, maxLines = 3,
        )
        Note(
            stringResource(
                when {
                    plan == Plan.Lifetime && pass.owned.any { it.renews } -> R.string.plan_still_renews
                    plan != null -> R.string.plan_all_on
                    left > 0 -> R.string.free_note
                    else -> R.string.free_over_note
                },
            ),
        )
        if (offers.pending) Note(stringResource(R.string.plan_pending))
        if (offers.failed) Note(stringResource(R.string.plan_failed))

        // Two subscriptions would both be charged, so a second one is not on offer. Changing it is done where it is paid.
        val open = Plan.entries.reversed().filter { plan == null || plan.renews && it == Plan.Lifetime }
        if (open.isNotEmpty() && !offers.pending) {
            Section(stringResource(if (plan == null) R.string.plan_choose else R.string.plan_instead))
            when (offers.state) {
                Offers.State.Asking -> Note(stringResource(R.string.plan_asking))
                Offers.State.Unreachable -> {
                    Note(stringResource(R.string.plan_unreachable))
                    ActionRow(stringResource(R.string.try_again), onClick = onAgain)
                }
                Offers.State.Ready -> open.forEach { option ->
                    val price = offers.prices[option] ?: return@forEach
                    NavRow(
                        planName(option), price,
                        stringResource(
                            when {
                                plan != null -> R.string.plan_switch_note
                                option == Plan.Lifetime -> R.string.plan_lifetime_note
                                option == Plan.Yearly -> R.string.plan_yearly_note
                                else -> R.string.plan_monthly_note
                            },
                        ),
                    ) { onBuy(option) }
                }
            }
        }
        if (pass.owned.any { it.renews }) NavRow(stringResource(R.string.plan_manage), note = stringResource(R.string.plan_manage_note), onClick = onManage)
        if (plan == null && offers.state == Offers.State.Ready) ActionRow(stringResource(R.string.plan_restore), stringResource(R.string.plan_restore_note), onAgain)
        Label(
            stringResource(R.string.plan_private), Modifier.padding(horizontal = Grid.edge, vertical = 20.dp),
            size = 14.sp, color = Ink.dim, maxLines = 8, lineHeight = 21.sp,
        )
    }
}
