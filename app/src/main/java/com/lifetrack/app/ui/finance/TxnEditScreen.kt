package com.lifetrack.app.ui.finance

import com.lifetrack.app.data.LinkType
import com.lifetrack.app.ui.links.LinksBlock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lifetrack.app.data.CategoryKind
import com.lifetrack.app.data.Person
import com.lifetrack.app.data.Txn
import com.lifetrack.app.data.TxnSplit
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.data.categoryLabel
import com.lifetrack.app.data.now
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.Choices
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.ConfirmDialog
import com.lifetrack.app.ui.components.DateField
import com.lifetrack.app.ui.components.Field
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.components.Pill
import com.lifetrack.app.ui.components.Screen
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.formatMoney
import com.lifetrack.app.util.moneyInput
import com.lifetrack.app.util.parseMoney
import com.lifetrack.app.util.today

/** One row of a split: which category and how much. */
private class SplitRow(categoryId: String?, amount: String) {
    var categoryId by mutableStateOf(categoryId)
    var amount by mutableStateOf(amount)
}

/**
 * Add or change a transaction.
 * [id] is set when editing; [startType] and [startPerson] pre-fill a new entry.
 */
@Composable
fun TxnEditScreen(id: String?, startType: String?, startPerson: String?, nav: NavController) {
    val app = app()
    val st = app.store
    val accounts by st.accounts.collectAsStateWithLifecycle()
    val categories by st.categories.collectAsStateWithLifecycle()
    val people by st.people.collectAsStateWithLifecycle()
    val allTxns by st.txns.collectAsStateWithLifecycle()
    val allSplits by st.splits.collectAsStateWithLifecycle()
    val existing = allTxns.firstOrNull { it.id == id }
    val existingSplits = allSplits.filter { it.txnId == id }

    // The form's values. They start from the existing transaction when editing.
    var type by remember(existing?.id) { mutableStateOf(existing?.type ?: TxnType.entries.firstOrNull { it.name == startType } ?: TxnType.EXPENSE) }
    var amount by remember(existing?.id) { mutableStateOf(moneyInput(existing?.amount)) }
    var date by remember(existing?.id) { mutableStateOf(existing?.date ?: today()) }
    var accountId by remember(existing?.id) { mutableStateOf(existing?.accountId) }
    var toAccountId by remember(existing?.id) { mutableStateOf(existing?.toAccountId) }
    var personId by remember(existing?.id) { mutableStateOf(existing?.personId ?: startPerson) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var categoryId by remember(existing?.id, existingSplits.size) { mutableStateOf(existingSplits.firstOrNull()?.categoryId) }
    var split by remember(existing?.id, existingSplits.size) { mutableStateOf(existingSplits.size > 1) }
    val rows = remember(existing?.id, existingSplits.size) {
        mutableStateListOf<SplitRow>().apply {
            if (existingSplits.size > 1) existingSplits.forEach { add(SplitRow(it.categoryId, moneyInput(it.amount))) }
        }
    }
    var newPerson by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }

    if (accountId == null && accounts.isNotEmpty()) accountId = accounts.first().id

    val kind = if (type == TxnType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val cats = categories.filter { it.kind == kind }
    val total = parseMoney(amount) ?: 0L
    val splitTotal = rows.sumOf { parseMoney(it.amount) ?: 0L }

    val problem: String? = when {
        accounts.isEmpty() -> "Add an account first"
        total <= 0 -> "Enter an amount"
        accountId == null -> "Choose an account"
        type == TxnType.TRANSFER && (toAccountId == null || toAccountId == accountId) -> "Choose a different account to move the money to"
        type.needsPerson && personId == null -> "Choose a person"
        type.needsCategory && !split && categoryId == null -> "Choose a category"
        type.needsCategory && split && rows.any { it.categoryId == null || (parseMoney(it.amount) ?: 0L) <= 0 } -> "Fill every split row"
        type.needsCategory && split && splitTotal != total -> "Split rows add up to ${formatMoney(splitTotal)}, not ${formatMoney(total)}"
        else -> null
    }

    fun save() {
        val txn = (existing ?: Txn(date = date, type = type, amount = total, accountId = accountId!!)).copy(
            date = date, type = type, amount = total, accountId = accountId!!,
            toAccountId = if (type == TxnType.TRANSFER) toAccountId else null,
            personId = if (type.needsPerson) personId else null,
            note = note.trim(), updatedAt = now(),
        )
        val parts = when {
            !type.needsCategory -> emptyList()
            split -> rows.map { TxnSplit(txnId = txn.id, categoryId = it.categoryId!!, amount = parseMoney(it.amount)!!) }
            else -> listOf(TxnSplit(txnId = txn.id, categoryId = categoryId!!, amount = total))
        }
        app.io { app.db.finance().saveTxn(txn, parts) }
        nav.popBackStack()
    }

    Screen(
        if (existing == null) "New ${type.label.lowercase()}" else "Edit ${type.label.lowercase()}",
        onBack = { nav.popBackStack() },
        actions = { if (existing != null) CircleButton(Icons.Filled.Delete, "Delete", container = Lt.Surface, tint = Lt.Danger) { askDelete = true } },
        bottomSpace = 40.dp,
    ) {
        item { Choices(TxnType.entries, type, { it.label }, color = Lt.Finance) { type = it; if (it.needsCategory) categoryId = null } }
        item { Field(amount, { amount = it }, "Amount (₹)", number = true) }
        item { DateField("Date", date) { if (it != null) date = it } }

        item { Label(if (type == TxnType.TRANSFER) "From account" else "Account") }
        if (accounts.isEmpty()) {
            item { Pill("Add an account first", idle = Lt.Surface, onClick = { nav.navigate(Routes.account()) }) }
        } else {
            item { Choices(accounts, accounts.firstOrNull { it.id == accountId }, { it.name }) { accountId = it.id } }
        }
        if (type == TxnType.TRANSFER) {
            item { Label("To account") }
            item { Choices(accounts.filter { it.id != accountId }, accounts.firstOrNull { it.id == toAccountId }, { it.name }) { toAccountId = it.id } }
        }

        if (type.needsCategory) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Label("Category") }
                    Pill(if (split) "Single category" else "Split across categories", idle = Lt.Surface, onClick = {
                        split = !split
                        if (split && rows.isEmpty()) {
                            rows.add(SplitRow(categoryId, amount))
                            rows.add(SplitRow(null, ""))
                        }
                    })
                }
            }
            if (!split) {
                item { Choices(cats, cats.firstOrNull { it.id == categoryId }, { categoryLabel(it, categories) }, color = Lt.Finance) { categoryId = it.id } }
            } else {
                items(rows.size) { i ->
                    val row = rows[i]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            Pill(
                                cats.firstOrNull { it.id == row.categoryId }?.let { categoryLabel(it, categories) } ?: "Category",
                                selected = row.categoryId != null, color = Lt.Finance, idle = Lt.Surface, onClick = { menu = true },
                            )
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                cats.forEach { c ->
                                    DropdownMenuItem(text = { Text(categoryLabel(c, categories)) }, onClick = { row.categoryId = c.id; menu = false })
                                }
                            }
                        }
                        Field(row.amount, { row.amount = it }, "Amount", Modifier.weight(1f), number = true)
                        if (rows.size > 2) CircleButton(Icons.Filled.Close, "Remove row", container = Lt.Surface, size = 36.dp) { rows.removeAt(i) }
                    }
                }
                item { Pill("+ Add row", idle = Lt.Surface, onClick = { rows.add(SplitRow(null, "")) }) }
            }
        }

        if (type.needsPerson) {
            item { Label("Person") }
            if (people.isNotEmpty()) {
                item { Choices(people, people.firstOrNull { it.id == personId }, { it.name }) { personId = it.id } }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(newPerson, { newPerson = it }, "New person", Modifier.weight(1f))
                    Pill("Add", idle = Lt.Surface, onClick = {
                        val name = newPerson.trim()
                        if (name.isNotEmpty()) {
                            val p = Person(name = name)
                            app.io { app.db.finance().save(p) }
                            personId = p.id
                            newPerson = ""
                        }
                    })
                }
            }
        }

        item { Field(note, { note = it }, "Note (optional)") }
        if (problem != null) item { Text(problem, color = Lt.Muted, style = MaterialTheme.typography.bodyMedium) }
        if (existing != null) item { LinksBlock(LinkType.TXN, existing.id, nav) }
        item { BigButton("Save", color = Lt.Finance, enabled = problem == null, onClick = ::save) }
    }

    if (askDelete && existing != null) {
        ConfirmDialog("Delete this entry?", "It will be removed from your balances.", onDismiss = { askDelete = false }) {
            app.io { app.db.finance().save(existing.copy(deleted = true, updatedAt = now())) }
            nav.popBackStack()
        }
    }
}
