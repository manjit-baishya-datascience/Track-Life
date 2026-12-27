package com.lifetrack.app.ui.finance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import com.lifetrack.app.data.Account
import com.lifetrack.app.data.Category
import com.lifetrack.app.data.Person
import com.lifetrack.app.data.Txn
import com.lifetrack.app.data.TxnSplit
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.data.balances
import com.lifetrack.app.data.categoryLabel
import com.lifetrack.app.data.totalOf
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.Bar
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.EmptyNote
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.RowCard
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.budgetPeriod
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.formatShortDate

/** Finance tab: this month's spending, shortcuts, account balances and the latest entries. */
@Composable
fun FinanceScreen(nav: NavController) {
    val st = app().store
    val txns by st.txns.collectAsStateWithLifecycle()
    val splits by st.splits.collectAsStateWithLifecycle()
    val accounts by st.accounts.collectAsStateWithLifecycle()
    val categories by st.categories.collectAsStateWithLifecycle()
    val people by st.people.collectAsStateWithLifecycle()
    val budgets by st.budgets.collectAsStateWithLifecycle()
    val settings by st.settings.collectAsStateWithLifecycle()

    val (from, to) = budgetPeriod(settings?.monthStartDay ?: 4)
    val spent = totalOf(txns, TxnType.EXPENSE, from, to)
    val income = totalOf(txns, TxnType.INCOME, from, to)
    val overall = budgets.firstOrNull { it.categoryId == null }?.monthlyLimit
    val bal = balances(accounts, txns)

    Screen("Finance") {
        item {
            BigCard(Lt.Finance) {
                Text("Spent ${formatShortDate(from)} – ${formatShortDate(to)}", style = MaterialTheme.typography.bodyMedium)
                Text(money(spent), style = MaterialTheme.typography.displaySmall)
                if (overall != null && overall > 0) {
                    Spacer(Modifier.height(12.dp))
                    Bar(spent.toFloat() / overall)
                    Spacer(Modifier.height(6.dp))
                    val left = overall - spent
                    Text(
                        if (left >= 0) "${money(left)} left of ${money(overall)}" else "${money(-left)} over the ${money(overall)} budget",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Income ${money(income)}", idle = Color.White, idleInk = Lt.Ink)
                    Pill("+ Expense", idle = Lt.Ink, idleInk = Color.White, onClick = { nav.navigate(Routes.txn(type = "EXPENSE")) })
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "Transactions" to Routes.TXNS, "Accounts" to Routes.ACCOUNTS, "Budgets" to Routes.BUDGETS,
                    "Goals" to Routes.GOALS, "Lent & borrowed" to Routes.PEOPLE, "Categories" to Routes.CATEGORIES,
                ).forEach { (label, route) -> Pill(label, idle = Lt.Surface, onClick = { nav.navigate(route) }) }
            }
        }

        item { Label("Accounts") }
        if (accounts.isEmpty()) {
            item {
                BigCard(Lt.Surface, onClick = { nav.navigate(Routes.account()) }) {
                    Text("Add your first account", style = MaterialTheme.typography.titleMedium)
                    Text("Cash, a bank account, a credit card, a wallet or a loan.", color = Lt.Muted)
                }
            }
        } else {
            items(accounts.size, key = { accounts[it].id }) { i ->
                val a = accounts[i]
                RowCard(a.name, subtitle = a.type.label, onClick = { nav.navigate(Routes.account(a.id)) }) {
                    Text(money(bal[a.id] ?: 0L), style = MaterialTheme.typography.titleMedium, color = Lt.Text)
                }
            }
            item {
                RowCard("Net worth") {
                    Text(money(bal.values.sum()), style = MaterialTheme.typography.titleMedium, color = Lt.Finance)
                }
            }
        }

        item { Label("Recent") }
        if (txns.isEmpty()) item { EmptyNote("No transactions yet. Tap + to add one.") }
        val recent = txns.take(6)
        items(recent.size, key = { "t" + recent[it].id }) { i ->
            TxnRow(recent[i], splits, categories, accounts, people) { nav.navigate(Routes.txn(id = recent[i].id)) }
        }
        if (txns.size > 6) item { Pill("See all ${txns.size} transactions", idle = Lt.Surface, onClick = { nav.navigate(Routes.TXNS) }) }
    }
}

/** One line in a list of transactions. */
@Composable
fun TxnRow(
    t: Txn,
    splits: List<TxnSplit>,
    categories: List<Category>,
    accounts: List<Account>,
    people: List<Person>,
    onClick: () -> Unit,
) {
    val account = accounts.firstOrNull { it.id == t.accountId }?.name ?: "Deleted account"
    val person = people.firstOrNull { it.id == t.personId }?.name ?: "someone"
    val mine = splits.filter { it.txnId == t.id }
    val title = when (t.type) {
        TxnType.EXPENSE, TxnType.INCOME -> when {
            mine.size > 1 -> "Split over ${mine.size} categories"
            else -> categories.firstOrNull { it.id == mine.firstOrNull()?.categoryId }?.let { categoryLabel(it, categories) } ?: t.type.label
        }
        TxnType.TRANSFER -> "$account → ${accounts.firstOrNull { it.id == t.toAccountId }?.name ?: "?"}"
        TxnType.LENT -> "Lent to $person"
        TxnType.BORROWED -> "Borrowed from $person"
        TxnType.RECEIVED_BACK -> "Got back from $person"
        TxnType.PAID_BACK -> "Paid back to $person"
    }
    val sub = listOfNotNull(
        if (t.type == TxnType.TRANSFER) null else account,
        formatDate(t.date),
        t.note.ifBlank { null },
    ).joinToString(" · ")
    val incoming = !t.type.isOutflow
    RowCard(title, subtitle = sub, onClick = onClick) {
        Text(
            when {
                t.type == TxnType.TRANSFER -> money(t.amount)
                incoming -> "+" + money(t.amount)
                else -> "-" + money(t.amount)
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (incoming) Lt.Finance else Lt.Text,
        )
    }
}

/** Every transaction, newest first, grouped by day. */
@Composable
fun TxnListScreen(nav: NavController) {
    val st = app().store
    val txns by st.txns.collectAsStateWithLifecycle()
    val splits by st.splits.collectAsStateWithLifecycle()
    val accounts by st.accounts.collectAsStateWithLifecycle()
    val categories by st.categories.collectAsStateWithLifecycle()
    val people by st.people.collectAsStateWithLifecycle()
    val filters = listOf("All", "Expense", "Income", "Transfer", "Lent & borrowed")
    var filter by remember { mutableStateOf("All") }

    val shown = txns.filter {
        when (filter) {
            "Expense" -> it.type == TxnType.EXPENSE
            "Income" -> it.type == TxnType.INCOME
            "Transfer" -> it.type == TxnType.TRANSFER
            "Lent & borrowed" -> it.type.needsPerson
            else -> true
        }
    }
    Screen(
        "Transactions",
        onBack = { nav.popBackStack() },
        actions = { CircleButton(Icons.Filled.Add, "Add transaction", container = Color.White, tint = Lt.Ink) { nav.navigate(Routes.txn(type = "EXPENSE")) } },
        bottomSpace = 40.dp,
    ) {
        item { Choices(filters, filter, { it }, color = Lt.Finance) { filter = it } }
        if (shown.isEmpty()) item { EmptyNote("Nothing here yet.") }
        shown.groupBy { it.date }.forEach { (day, list) ->
            item(key = "d$day") { Label(formatDate(day)) }
            items(list.size, key = { list[it].id }) { i ->
                TxnRow(list[i], splits, categories, accounts, people) { nav.navigate(Routes.txn(id = list[i].id)) }
            }
        }
    }
}
