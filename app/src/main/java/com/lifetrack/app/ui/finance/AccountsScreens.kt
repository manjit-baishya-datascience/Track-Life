package com.lifetrack.app.ui.finance

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.Account
import com.lifetrack.app.data.AccountType
import com.lifetrack.app.data.balances
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.formatMoney
import com.lifetrack.app.util.moneyInput
import com.lifetrack.app.util.parseMoney

private fun ordinal(day: Int): String = when {
    day in 11..13 -> "${day}th"
    day % 10 == 1 -> "${day}st"
    day % 10 == 2 -> "${day}nd"
    day % 10 == 3 -> "${day}rd"
    else -> "${day}th"
}

/** Extra line under an account name: card due date, loan EMI and so on. */
private fun accountDetails(a: Account): String = listOfNotNull(
    a.type.label,
    a.creditLimit?.let { "limit ${formatMoney(it)}" },
    a.statementDay?.let { "statement on the ${ordinal(it)}" },
    a.dueDay?.let { "pay by the ${ordinal(it)}" },
    a.emiAmount?.let { "EMI ${formatMoney(it)}" + (a.emiDay?.let { d -> " on the ${ordinal(d)}" } ?: "") },
    a.interestRate?.let { "$it% interest" },
    a.loanEndDate?.let { "ends ${formatDate(it)}" },
).joinToString(" · ")

@Composable
fun AccountsScreen(nav: NavController) {
    val st = app().store
    val accounts by st.accounts.collectAsStateWithLifecycle()
    val txns by st.txns.collectAsStateWithLifecycle()
    val bal = balances(accounts, txns)
    Screen(
        "Accounts",
        onBack = { nav.popBackStack() },
        actions = { CircleButton(Icons.Filled.Add, "Add account", container = Color.White, tint = Lt.Ink) { nav.navigate(Routes.account()) } },
        bottomSpace = 40.dp,
    ) {
        if (accounts.isEmpty()) item { EmptyNote("No accounts yet. Tap + to add cash, a bank account, a card, a wallet or a loan.") }
        AccountType.entries.forEach { type ->
            val list = accounts.filter { it.type == type }
            if (list.isNotEmpty()) {
                item(key = type.name) { Label(type.label) }
                items(list.size, key = { list[it].id }) { i ->
                    val a = list[i]
                    RowCard(a.name, subtitle = accountDetails(a), onClick = { nav.navigate(Routes.account(a.id)) }) {
                        val b = bal[a.id] ?: 0L
                        Text(money(b), style = MaterialTheme.typography.titleMedium, color = if (b < 0) Lt.Danger else Lt.Text)
                    }
                }
            }
        }
    }
}

@Composable
fun AccountEditScreen(id: String?, back: () -> Unit) {
    val app = app()
    val accounts by app.store.accounts.collectAsStateWithLifecycle()
    val existing = accounts.firstOrNull { it.id == id }
    val k = existing?.id

    var name by remember(k) { mutableStateOf(existing?.name ?: "") }
    var type by remember(k) { mutableStateOf(existing?.type ?: AccountType.BANK) }
    // For cards and loans the box shows what you owe as a positive number; it is stored as negative.
    var opening by remember(k) { mutableStateOf(moneyInput(existing?.openingBalance?.let { kotlin.math.abs(it) })) }
    var limit by remember(k) { mutableStateOf(moneyInput(existing?.creditLimit)) }
    var statementDay by remember(k) { mutableStateOf(existing?.statementDay?.toString() ?: "") }
    var dueDay by remember(k) { mutableStateOf(existing?.dueDay?.toString() ?: "") }
    var principal by remember(k) { mutableStateOf(moneyInput(existing?.loanPrincipal)) }
    var rate by remember(k) { mutableStateOf(existing?.interestRate?.toString() ?: "") }
    var emi by remember(k) { mutableStateOf(moneyInput(existing?.emiAmount)) }
    var emiDay by remember(k) { mutableStateOf(existing?.emiDay?.toString() ?: "") }
    var endDate by remember(k) { mutableStateOf(existing?.loanEndDate) }
    var askDelete by remember { mutableStateOf(false) }

    val owes = type == AccountType.CARD || type == AccountType.LOAN
    fun day(text: String) = text.trim().toIntOrNull()?.takeIf { it in 1..31 }

    fun save() {
        val open = parseMoney(opening) ?: 0L
        val base = existing ?: Account(name = name, type = type)
        val a = base.copy(
            name = name.trim(), type = type,
            openingBalance = if (owes) -open else open,
            creditLimit = if (type == AccountType.CARD) parseMoney(limit) else null,
            statementDay = if (type == AccountType.CARD) day(statementDay) else null,
            dueDay = if (type == AccountType.CARD) day(dueDay) else null,
            loanPrincipal = if (type == AccountType.LOAN) parseMoney(principal) else null,
            interestRate = if (type == AccountType.LOAN) rate.trim().toDoubleOrNull() else null,
            emiAmount = if (type == AccountType.LOAN) parseMoney(emi) else null,
            emiDay = if (type == AccountType.LOAN) day(emiDay) else null,
            loanEndDate = if (type == AccountType.LOAN) endDate else null,
            updatedAt = now(),
        )
        app.io { app.db.finance().save(a) }
        back()
    }

    Screen(
        if (existing == null) "New account" else "Edit account",
        onBack = back,
        actions = { if (existing != null) CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { Field(name, { name = it }, "Name, for example HDFC savings") }
        item { Choices(AccountType.entries, type, { it.label }, color = Lt.Finance) { type = it } }
        item {
            Field(
                opening, { opening = it },
                if (owes) "Amount you owe right now (₹)" else "Balance right now (₹)", number = true,
            )
        }
        if (type == AccountType.CARD) {
            item { Label("Credit card") }
            item { Field(limit, { limit = it }, "Credit limit (₹)", number = true) }
            item { Field(statementDay, { statementDay = it }, "Statement day of month (1-31)", number = true) }
            item { Field(dueDay, { dueDay = it }, "Payment due day of month (1-31)", number = true) }
        }
        if (type == AccountType.LOAN) {
            item { Label("Loan") }
            item { Field(principal, { principal = it }, "Original loan amount (₹)", number = true) }
            item { Field(rate, { rate = it }, "Interest rate (% per year)", number = true) }
            item { Field(emi, { emi = it }, "EMI amount (₹)", number = true) }
            item { Field(emiDay, { emiDay = it }, "EMI day of month (1-31)", number = true) }
            item { DateField("Loan ends", endDate, allowClear = true) { endDate = it } }
            item { Text("To record an EMI, add a Transfer from your bank account to this loan.", color = Lt.Muted, style = MaterialTheme.typography.bodyMedium) }
        }
        if (type == AccountType.CARD) {
            item { Text("To record a card bill payment, add a Transfer from your bank account to this card.", color = Lt.Muted, style = MaterialTheme.typography.bodyMedium) }
        }
        item { BigButton("Save", color = Lt.Finance, enabled = name.isNotBlank(), onClick = ::save) }
    }

    if (askDelete && existing != null) {
        ConfirmDialog("Delete ${existing.name}?", "The account disappears from your balances. Its transactions stay in the list.", onDismiss = { askDelete = false }) {
            app.io { app.db.finance().save(existing.copy(deleted = true, updatedAt = now())) }
            back()
        }
    }
}
