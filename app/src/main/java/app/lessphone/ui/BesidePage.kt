package app.lessphone.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lessphone.R
import app.lessphone.core.AppItem
import app.lessphone.core.Catalog
import app.lessphone.core.Prompt
import app.lessphone.core.Rules

/** Where an app stands right now, as it is shown beside its name. */
data class LimitState(
    /** What is in the way of it, other than the usual question. */
    val stopped: Prompt?,
    val visitLeftMs: Long?,
    val leftToday: Int?,
    val usedMs: Long,
    val pauses: Boolean,
) {
    companion object {
        fun of(host: LauncherHost, rules: Rules, pkg: String): LimitState {
            return LimitState(
                host.standing(pkg)?.takeUnless { it is Prompt.Ask },
                host.sessionLeft(pkg), host.leftToday(pkg), host.useToday(pkg).ms,
                pkg in rules.timed,
            )
        }
    }
}

/** Everything that has a limit of any kind and is still on the phone, by name. */
fun limitedApps(rules: Rules, catalog: Catalog, exempt: Set<String>): List<AppItem> {
    val limited = rules.limited - exempt
    return (catalog.packages + catalog.feeds + catalog.sites(limited))
        .filter { it.entry.place in limited }.distinctBy { it.entry.place }.sortedBy { it.name.lowercase() }
}

/** Rows that fit before the settings below are pushed out of reach. */
private const val SHOWN = 6

/** The first page beside another home screen: what is limited, where each app stands, and what to do at once. */
@Composable
fun BesideOverview(
    apps: List<AppItem>,
    state: @Composable (String) -> LimitState,
    problems: List<Notice>,
    blockedAll: String?,
    /** Null while there is no distracting app to block. */
    onBlockAll: (() -> Unit)?,
    onApp: (AppItem) -> Unit,
    onAdd: () -> Unit,
    dayStart: Int,
) {
    OffRows(problems)
    Section(stringResource(R.string.your_limits))
    if (apps.isEmpty()) {
        Note(stringResource(R.string.no_limits_yet))
    } else {
        var all by rememberSaveable { mutableStateOf(false) }
        (if (all) apps else apps.take(SHOWN)).forEach { app ->
            NavRow(app.name, note = stateText(state(app.entry.place), dayStart)) { onApp(app) }
        }
        if (!all && apps.size > SHOWN) ActionRow(stringResource(R.string.show_all, apps.size)) { all = true }
    }
    ActionRow(stringResource(R.string.limit_any), onClick = onAdd)
    if (onBlockAll != null) NavRow(stringResource(R.string.block_all_title), blockedAll, onClick = onBlockAll)
    Hairline(Modifier.padding(horizontal = Grid.edge, vertical = 10.dp))
}

/** The one thing most worth knowing about an app. */
@Composable
private fun stateText(state: LimitState, dayStart: Int): String? {
    val visit = state.visitLeftMs?.let { ((it + 59_999) / 60_000).toInt() }
    val left = state.leftToday
    return when {
        state.stopped != null -> stopTitle(state.stopped, dayStart)
        // Extra time can still be running after the daily allowance is exhausted.
        visit != null && (left == null || left <= 0 || visit <= left) -> stringResource(R.string.left_visit, visit)
        left != null && left > 0 -> pluralStringResource(R.plurals.minutes_left, left, left)
        state.usedMs >= 60_000 -> stringResource(R.string.time_today, duration(state.usedMs))
        state.pauses -> stringResource(R.string.pauses_first)
        else -> null
    }
}
