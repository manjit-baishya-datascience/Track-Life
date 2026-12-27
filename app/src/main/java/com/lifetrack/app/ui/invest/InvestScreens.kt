package com.lifetrack.app.ui.invest

import com.lifetrack.app.data.LinkType
import com.lifetrack.app.ui.links.LinksBlock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.App
import com.lifetrack.app.data.InvestEntry
import com.lifetrack.app.data.InvestEntryType
import com.lifetrack.app.data.InvestKind
import com.lifetrack.app.data.InvestOps
import com.lifetrack.app.data.InvestTotals
import com.lifetrack.app.data.Investment
import com.lifetrack.app.data.SipPlan
import com.lifetrack.app.data.formatPercent
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.FormDialog
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.SwitchRow
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.moneyInput
import com.lifetrack.app.util.parseMoney
import com.lifetrack.app.util.today

/** A SIP shows its Log button from this many days before it is due. */
private const val SIP_SOON_DAYS = 3

/** Records the instalment that is due and moves the plan to the next month. */
internal fun logSip(app: App, plan: SipPlan) {
    val entry = InvestEntry(investmentId = plan.investmentId, date = plan.nextDate, type = InvestEntryType.BUY, amount = plan.amount, note = "SIP")
    val next = plan.copy(nextDate = InvestOps.nextSipDate(plan.nextDate, plan.dayOfMonth), updatedAt = now())
    app.io { app.db.invest().logSip(entry, next) }
}

/** "Gain ₹1,200 · 12.5%" or "Loss ₹300 · -3.0%" */
@Composable
private fun gainText(t: InvestTotals): String? {
    val gain = t.gain ?: return null
    val percent = t.returnPercent?.let { " · " + formatPercent(it) } ?: ""
    return (if (gain >= 0) "Gain " + money(gain) else "Loss " + money(-gain)) + percent
}

/** Investments: totals on top, SIPs that are due, then every holding. */
@Composable
fun InvestmentsScreen(nav: NavController) {
    val app = app()
    val st = app.store
    val investments by st.investments.collectAsStateWithLifecycle()
    val entries by st.investEntries.collectAsStateWithLifecycle()
    val sips by st.sips.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val today = today()
    val names = investments.associate { it.id to it.name }
    val (total, hasValues) = InvestOps.portfolio(investments, entries)

    Screen("Investments", onBack = { nav.popBackStack() }, bottomSpace = 40.dp) {
        item {
            BigCard(Lt.Investments) {
                Text("Invested", style = MaterialTheme.typography.bodyMedium)
                Text(money(total.invested), style = MaterialTheme.typography.displaySmall)
                if (hasValues) {
                    Text("Worth ${money(total.value ?: 0)} now", style = MaterialTheme.typography.bodyLarge)
                    gainText(total)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
                if (total.dividends > 0) Text("Dividends ${money(total.dividends)}", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                Pill("+ Investment", idle = Lt.Ink, idleInk = Color.White, onClick = { adding = true })
            }
        }

        val due = sips.filter { it.active && it.nextDate <= today + SIP_SOON_DAYS }
        if (due.isNotEmpty()) {
            item { Label("SIPs due") }
            items(due.size, key = { "sip" + due[it].id }) { i ->
                val p = due[i]
                RowCard(
                    names[p.investmentId] ?: "Investment",
                    subtitle = money(p.amount) + " · " + (if (p.nextDate < today) "was due " else "due ") + formatDate(p.nextDate),
                    onClick = { nav.navigate(Routes.investment(p.investmentId)) },
                ) {
                    Pill("Log", idle = Lt.Investments, idleInk = Lt.Ink, onClick = { logSip(app, p) })
                }
            }
        }

        item { Label("Holdings") }
        if (investments.isEmpty()) {
            item { EmptyNote("Nothing here yet. Add a fund, then log what you invest and set up its SIP.") }
        }
        items(investments.size, key = { investments[it].id }) { i ->
            val inv = investments[i]
            val t = InvestOps.totals(inv, entries)
            RowCard(
                inv.name,
                subtitle = inv.kind.label + " · invested " + money(t.invested),
                onClick = { nav.navigate(Routes.investment(inv.id)) },
            ) {
                if (t.value != null) Text(money(t.value), style = MaterialTheme.typography.titleMedium, color = Lt.Text)
            }
        }
    }

    if (adding) {
        InvestmentDialog(null, onDismiss = { adding = false }, onDelete = null) { name, kind, note ->
            val inv = Investment(name = name, kind = kind, note = note)
            app.io { app.db.invest().save(inv) }
            nav.navigate(Routes.investment(inv.id))
        }
    }
}

/** One investment: its numbers, SIP plans, maturity date and every entry. */
@Composable
fun InvestmentScreen(id: String, nav: NavController) {
    val back: () -> Unit = { nav.popBackStack() }
    val app = app()
    val st = app.store
    val dao = app.db.invest()
    val investments by st.investments.collectAsStateWithLifecycle()
    val allEntries by st.investEntries.collectAsStateWithLifecycle()
    val allSips by st.sips.collectAsStateWithLifecycle()

    val inv = investments.firstOrNull { it.id == id }
    if (inv == null) {
        Screen("Investment", onBack = back) {}
        return
    }
    val entries = allEntries.filter { it.investmentId == id }
    val sips = allSips.filter { it.investmentId == id }
    val t = InvestOps.totals(inv, allEntries)
    val today = today()

    var editing by remember { mutableStateOf(false) }
    var valueOpen by remember { mutableStateOf(false) }
    var newEntry by remember { mutableStateOf<InvestEntryType?>(null) }
    var editEntry by remember { mutableStateOf<InvestEntry?>(null) }
    var newSip by remember { mutableStateOf(false) }
    var editSip by remember { mutableStateOf<SipPlan?>(null) }

    fun change(f: (Investment) -> Investment) = app.io { dao.save(f(inv).copy(updatedAt = now())) }

    Screen(
        inv.name,
        onBack = back,
        actions = { CircleButton(Icons.Filled.Edit, "Edit", container = Lt.Surface) { editing = true } },
        bottomSpace = 40.dp,
    ) {
        item {
            BigCard(Lt.Investments) {
                Text(inv.kind.label + " · invested", style = MaterialTheme.typography.bodyMedium)
                Text(money(t.invested), style = MaterialTheme.typography.displaySmall)
                if (t.value != null) {
                    Text(
                        "Worth ${money(t.value)}" + (inv.valueDate?.let { " · entered " + formatDate(it).lowercase() } ?: ""),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    gainText(t)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                } else {
                    Text("Enter what it is worth now to see your gain.", style = MaterialTheme.typography.bodyMedium)
                }
                if (t.sold > 0) Text("Withdrawn ${money(t.sold)}", style = MaterialTheme.typography.bodyLarge)
                if (t.dividends > 0) Text("Dividends ${money(t.dividends)}", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("+ Invest", idle = Lt.Ink, idleInk = Color.White, onClick = { newEntry = InvestEntryType.BUY })
                    Pill("Update value", idle = Color.White, idleInk = Lt.Ink, onClick = { valueOpen = true })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("+ Withdrawal", idle = Color.White, idleInk = Lt.Ink, onClick = { newEntry = InvestEntryType.SELL })
                    Pill("+ Dividend", idle = Color.White, idleInk = Lt.Ink, onClick = { newEntry = InvestEntryType.DIVIDEND })
                }
            }
        }

        item { Label("SIP") }
        items(sips.size, key = { "sip" + sips[it].id }) { i ->
            val p = sips[i]
            RowCard(
                "${money(p.amount)} on day ${p.dayOfMonth} of each month",
                subtitle = if (!p.active) "Paused" else (if (p.nextDate < today) "Was due " else "Next: ") + formatDate(p.nextDate),
                onClick = { editSip = p },
            ) {
                if (p.active && p.nextDate <= today + SIP_SOON_DAYS) {
                    Pill("Log", idle = Lt.Investments, idleInk = Lt.Ink, onClick = { logSip(app, p) })
                }
            }
        }
        item { Pill("+ SIP", idle = Lt.Surface, onClick = { newSip = true }) }

        item { Label("Maturity") }
        item { DateField("Maturity date", inv.maturityDate, allowClear = true) { day -> change { it.copy(maturityDate = day, maturityReminder = it.maturityReminder && day != null) } } }
        if (inv.maturityDate != null) {
            item { SwitchRow("Remind me on that day", inv.maturityReminder) { on -> change { it.copy(maturityReminder = on) } } }
        }

        item { Label("Entries") }
        if (entries.isEmpty()) item { EmptyNote("No entries yet. Tap \"+ Invest\" to log the first one.") }
        items(entries.size, key = { entries[it].id }) { i ->
            val e = entries[i]
            RowCard(e.type.label, subtitle = formatDate(e.date) + if (e.note.isNotEmpty()) " · " + e.note else "", onClick = { editEntry = e }) {
                Text(money(e.amount), style = MaterialTheme.typography.titleMedium, color = Lt.Text)
            }
        }
        item { LinksBlock(LinkType.INVESTMENT, id, nav) }
        if (inv.note.isNotEmpty()) {
            item { Label("Notes") }
            item { Text(inv.note, color = Lt.Text) }
        }
    }

    if (editing) {
        InvestmentDialog(
            inv, onDismiss = { editing = false },
            onDelete = { app.io { dao.save(inv.copy(deleted = true, updatedAt = now())) }; back() },
        ) { name, kind, note -> change { it.copy(name = name, kind = kind, note = note) } }
    }
    if (valueOpen) {
        var text by remember { mutableStateOf(moneyInput(inv.currentValue)) }
        val value = parseMoney(text)?.takeIf { it >= 0 }
        FormDialog(
            "What is it worth now?", onDismiss = { valueOpen = false },
            saveEnabled = value != null || text.isBlank(),
            onSave = { change { it.copy(currentValue = value, valueDate = if (value == null) null else today) } },
        ) {
            Field(text, { text = it }, "Current value", number = true)
            Text("Look it up in your fund app and type it here. Leave it empty to clear it.", color = Lt.Muted)
        }
    }
    val entryType = newEntry
    if (entryType != null || editEntry != null) {
        val e = editEntry
        EntryDialog(
            e, entryType ?: e!!.type,
            onDismiss = { newEntry = null; editEntry = null },
            onDelete = if (e == null) null else { { app.io { dao.save(e.copy(deleted = true, updatedAt = now())) } } },
        ) { type, amount, date, note ->
            val entry = e?.copy(type = type, amount = amount, date = date, note = note, updatedAt = now())
                ?: InvestEntry(investmentId = id, date = date, type = type, amount = amount, note = note)
            app.io { dao.save(entry) }
        }
    }
    if (newSip || editSip != null) {
        val p = editSip
        SipDialog(
            p, onDismiss = { newSip = false; editSip = null },
            onDelete = if (p == null) null else { { app.io { dao.save(p.copy(deleted = true, updatedAt = now())) } } },
        ) { amount, day, reminder, active ->
            // A new day of the month restarts the plan from the next such date.
            val next = if (p != null && p.dayOfMonth == day) p.nextDate else InvestOps.sipDateOnOrAfter(today, day)
            val plan = p?.copy(amount = amount, dayOfMonth = day, nextDate = next, reminder = reminder, active = active, updatedAt = now())
                ?: SipPlan(investmentId = id, amount = amount, dayOfMonth = day, nextDate = next, reminder = reminder)
            app.io { dao.save(plan) }
        }
    }
}

@Composable
private fun InvestmentDialog(inv: Investment?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (String, InvestKind, String) -> Unit) {
    var name by remember { mutableStateOf(inv?.name ?: "") }
    var kind by remember { mutableStateOf(inv?.kind ?: InvestKind.MUTUAL_FUND) }
    var note by remember { mutableStateOf(inv?.note ?: "") }
    FormDialog(
        if (inv == null) "New investment" else "Edit investment",
        onDismiss = onDismiss, saveEnabled = name.isNotBlank(),
        onSave = { onSave(name.trim(), kind, note.trim()) }, onDelete = onDelete,
    ) {
        Field(name, { name = it }, "Name, for example the fund's name")
        Choices(InvestKind.entries, kind, { it.label }, color = Lt.Investments) { kind = it }
        Field(note, { note = it }, "Notes (optional)", singleLine = false)
    }
}

@Composable
private fun EntryDialog(
    e: InvestEntry?, startType: InvestEntryType, onDismiss: () -> Unit, onDelete: (() -> Unit)?,
    onSave: (InvestEntryType, Long, Long, String) -> Unit,
) {
    var type by remember { mutableStateOf(startType) }
    var amount by remember { mutableStateOf(moneyInput(e?.amount)) }
    var date by remember { mutableStateOf(e?.date ?: today()) }
    var note by remember { mutableStateOf(e?.note ?: "") }
    val paise = parseMoney(amount)?.takeIf { it > 0 }
    FormDialog(
        if (e == null) "New entry" else "Edit entry",
        onDismiss = onDismiss, saveEnabled = paise != null,
        onSave = { onSave(type, paise!!, date, note.trim()) }, onDelete = onDelete,
    ) {
        Choices(InvestEntryType.entries, type, { it.label }, color = Lt.Investments) { type = it }
        Field(amount, { amount = it }, "Amount", number = true)
        DateField("Date", date) { if (it != null) date = it }
        Field(note, { note = it }, "Note (optional)")
    }
}

@Composable
private fun SipDialog(p: SipPlan?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Long, Int, Boolean, Boolean) -> Unit) {
    var amount by remember { mutableStateOf(moneyInput(p?.amount)) }
    var day by remember { mutableStateOf((p?.dayOfMonth ?: 5).toString()) }
    var reminder by remember { mutableStateOf(p?.reminder ?: true) }
    var active by remember { mutableStateOf(p?.active ?: true) }
    val paise = parseMoney(amount)?.takeIf { it > 0 }
    val d = day.toIntOrNull()?.takeIf { it in 1..31 }
    FormDialog(
        if (p == null) "New SIP" else "Edit SIP",
        onDismiss = onDismiss, saveEnabled = paise != null && d != null,
        onSave = { onSave(paise!!, d!!, reminder, active) }, onDelete = onDelete,
    ) {
        Field(amount, { amount = it }, "Amount each month", number = true)
        Field(day, { day = it.filter(Char::isDigit) }, "Day of the month (1-31)", number = true)
        SwitchRow("Remind me on the day", reminder) { reminder = it }
        if (p != null) SwitchRow("Active", active, subtitle = "Turn off to pause this SIP") { active = it }
    }
}
