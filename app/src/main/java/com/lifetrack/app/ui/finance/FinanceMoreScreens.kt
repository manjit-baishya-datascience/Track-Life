package com.lifetrack.app.ui.finance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.lifetrack.app.data.Budget
import com.lifetrack.app.data.Category
import com.lifetrack.app.data.CategoryKind
import com.lifetrack.app.data.GoalDeposit
import com.lifetrack.app.data.Person
import com.lifetrack.app.data.SavingsGoal
import com.lifetrack.app.data.now
import com.lifetrack.app.data.personBalances
import com.lifetrack.app.data.spentByCategory
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.ui.components.Bar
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
import com.lifetrack.app.ui.components.app
import com.lifetrack.app.ui.components.money
import com.lifetrack.app.ui.theme.Lt
import com.lifetrack.app.util.budgetPeriod
import com.lifetrack.app.util.formatDate
import com.lifetrack.app.util.formatShortDate
import com.lifetrack.app.util.moneyInput
import com.lifetrack.app.util.parseMoney
import com.lifetrack.app.util.today

// ---------------------------------------------------------------- Budgets

/** Monthly limits: one overall, and one per top-level expense category. Unused budget does not carry over. */
@Composable
fun BudgetsScreen(back: () -> Unit) {
    val app = app()
    val st = app.store
    val budgets by st.budgets.collectAsStateWithLifecycle()
    val categories by st.categories.collectAsStateWithLifecycle()
    val txns by st.txns.collectAsStateWithLifecycle()
    val splits by st.splits.collectAsStateWithLifecycle()
    val settings by st.settings.collectAsStateWithLifecycle()
    val (from, to) = budgetPeriod(settings?.monthStartDay ?: 4)
    val byCat = spentByCategory(txns, splits, from, to)
    val parents = categories.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null }

    /** Spending of a category including its sub-categories. */
    fun spentOf(c: Category): Long =
        (byCat[c.id] ?: 0L) + categories.filter { it.parentId == c.id }.sumOf { byCat[it.id] ?: 0L }

    // Which budget is being edited: "" = overall, a category id, or null = none.
    var editing by remember { mutableStateOf<String?>(null) }

    Screen("Budgets", onBack = back, bottomSpace = 40.dp) {
        item { Text("${formatShortDate(from)} – ${formatShortDate(to)}", color = Lt.Muted) }
        item {
            val limit = budgets.firstOrNull { it.categoryId == null }?.monthlyLimit
            val spent = byCat.values.sum()
            BigCard(Lt.Finance, onClick = { editing = "" }) {
                Text("Overall", style = MaterialTheme.typography.titleMedium)
                Text(money(spent), style = MaterialTheme.typography.headlineLarge)
                if (limit != null && limit > 0) {
                    Spacer(Modifier.height(10.dp))
                    Bar(spent.toFloat() / limit)
                    Spacer(Modifier.height(6.dp))
                    Text(if (spent <= limit) "${money(limit - spent)} left of ${money(limit)}" else "${money(spent - limit)} over ${money(limit)}")
                } else {
                    Text("Tap to set a monthly limit")
                }
            }
        }
        item { Label("By category") }
        items(parents.size, key = { parents[it].id }) { i ->
            val c = parents[i]
            val limit = budgets.firstOrNull { it.categoryId == c.id }?.monthlyLimit
            val spent = spentOf(c)
            BigCard(Lt.Surface, corner = 24.dp, padding = 16.dp, onClick = { editing = c.id }) {
                Row {
                    Text(c.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(if (limit != null) "${money(spent)} / ${money(limit)}" else money(spent), color = if (limit != null && spent > limit) Lt.Danger else Lt.Text)
                }
                if (limit != null && limit > 0) {
                    Spacer(Modifier.height(10.dp))
                    Bar(spent.toFloat() / limit, track = Lt.Surface2, fill = if (spent > limit) Lt.Danger else Lt.Finance)
                } else {
                    Text("No limit set", color = Lt.Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    editing?.let { key ->
        val categoryId = key.ifEmpty { null }
        val current = budgets.firstOrNull { it.categoryId == categoryId }
        var text by remember(key) { mutableStateOf(moneyInput(current?.monthlyLimit)) }
        FormDialog(
            title = if (categoryId == null) "Overall monthly budget" else "Budget for ${categories.firstOrNull { it.id == categoryId }?.name}",
            onDismiss = { editing = null },
            onSave = {
                val amount = parseMoney(text) ?: 0L
                app.io {
                    when {
                        amount > 0 -> app.db.finance().save((current ?: Budget(categoryId = categoryId, monthlyLimit = amount)).copy(monthlyLimit = amount, updatedAt = now()))
                        current != null -> app.db.finance().save(current.copy(deleted = true, updatedAt = now()))
                    }
                }
            },
        ) {
            Field(text, { text = it }, "Monthly limit (₹). Leave empty for none.", number = true)
        }
    }
}

// ---------------------------------------------------------------- Categories

@Composable
fun CategoriesScreen(back: () -> Unit) {
    val app = app()
    val categories by app.store.categories.collectAsStateWithLifecycle()
    var kind by remember { mutableStateOf(CategoryKind.EXPENSE) }
    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }
    val parents = categories.filter { it.kind == kind && it.parentId == null }

    Screen(
        "Categories", onBack = back,
        actions = { CircleButton(Icons.Filled.Add, "Add category", container = Color.White, tint = Lt.Ink) { adding = true } },
        bottomSpace = 40.dp,
    ) {
        item { Choices(CategoryKind.entries, kind, { if (it == CategoryKind.EXPENSE) "Expense" else "Income" }, color = Lt.Finance) { kind = it } }
        parents.forEach { p ->
            item(key = p.id) { RowCard(p.name, onClick = { editing = p }) }
            val children = categories.filter { it.parentId == p.id }
            items(children.size, key = { children[it].id }) { i ->
                RowCard("› " + children[i].name, modifier = Modifier.then(Modifier), subtitle = "inside ${p.name}", onClick = { editing = children[i] })
            }
        }
    }

    if (adding || editing != null) {
        val item = editing
        var name by remember(item?.id) { mutableStateOf(item?.name ?: "") }
        var parentId by remember(item?.id) { mutableStateOf(item?.parentId) }
        val hasChildren = item != null && categories.any { it.parentId == item.id }
        val close = { adding = false; editing = null }
        FormDialog(
            title = if (item == null) "New category" else "Edit category",
            onDismiss = close,
            saveEnabled = name.isNotBlank(),
            onSave = {
                val c = (item ?: Category(name = name, kind = kind)).copy(name = name.trim(), parentId = parentId, updatedAt = now())
                app.io { app.db.finance().save(c) }
            },
            onDelete = if (item != null && !hasChildren) ({ app.io { app.db.finance().save(item.copy(deleted = true, updatedAt = now())) } }) else null,
        ) {
            Field(name, { name = it }, "Name")
            if (!hasChildren) {
                Label("Inside (optional)")
                val options: List<Category?> = listOf<Category?>(null) + parents.filter { it.id != item?.id }
                Choices(options, options.firstOrNull { it?.id == parentId }, { it?.name ?: "None" }, color = Lt.Finance) { parentId = it?.id }
            }
        }
    }
}

// ---------------------------------------------------------------- Savings goals

@Composable
fun GoalsScreen(back: () -> Unit) {
    val app = app()
    val goals by app.store.goals.collectAsStateWithLifecycle()
    val deposits by app.store.deposits.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SavingsGoal?>(null) }
    var adding by remember { mutableStateOf(false) }
    var depositFor by remember { mutableStateOf<SavingsGoal?>(null) }

    Screen(
        "Savings goals", onBack = back,
        actions = { CircleButton(Icons.Filled.Add, "Add goal", container = Color.White, tint = Lt.Ink) { adding = true } },
        bottomSpace = 40.dp,
    ) {
        if (goals.isEmpty()) item { EmptyNote("No goals yet. Tap + to add one, for example \"Emergency fund\".") }
        items(goals.size, key = { goals[it].id }) { i ->
            val g = goals[i]
            val saved = deposits.filter { it.goalId == g.id }.sumOf { it.amount }
            BigCard(Lt.Finance) {
                Text(g.name, style = MaterialTheme.typography.titleMedium)
                Text(money(saved), style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(10.dp))
                Bar(if (g.target > 0) saved.toFloat() / g.target else 0f)
                Spacer(Modifier.height(6.dp))
                Text("of ${money(g.target)}" + (g.targetDate?.let { " by ${formatDate(it)}" } ?: ""))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("+ Add money", idle = Lt.Ink, idleInk = Color.White, onClick = { depositFor = g })
                    Pill("Edit", idle = Color.White, idleInk = Lt.Ink, onClick = { editing = g })
                }
            }
        }
    }

    if (adding || editing != null) {
        val g = editing
        var name by remember(g?.id) { mutableStateOf(g?.name ?: "") }
        var target by remember(g?.id) { mutableStateOf(moneyInput(g?.target)) }
        var date by remember(g?.id) { mutableStateOf(g?.targetDate) }
        FormDialog(
            title = if (g == null) "New goal" else "Edit goal",
            onDismiss = { adding = false; editing = null },
            saveEnabled = name.isNotBlank() && (parseMoney(target) ?: 0L) > 0,
            onSave = {
                val t = parseMoney(target) ?: 0L
                val goal = (g ?: SavingsGoal(name = name, target = t)).copy(name = name.trim(), target = t, targetDate = date, updatedAt = now())
                app.io { app.db.finance().save(goal) }
            },
            onDelete = if (g != null) ({ app.io { app.db.finance().save(g.copy(deleted = true, updatedAt = now())) } }) else null,
        ) {
            Field(name, { name = it }, "Goal name")
            Field(target, { target = it }, "Target amount (₹)", number = true)
            DateField("Target date", date, allowClear = true) { date = it }
        }
    }

    depositFor?.let { g ->
        var amount by remember(g.id) { mutableStateOf("") }
        var date by remember(g.id) { mutableStateOf(today()) }
        FormDialog(
            title = "Add to ${g.name}",
            onDismiss = { depositFor = null },
            saveEnabled = (parseMoney(amount) ?: 0L) != 0L,
            onSave = { app.io { app.db.finance().save(GoalDeposit(goalId = g.id, date = date, amount = parseMoney(amount) ?: 0L)) } },
        ) {
            Field(amount, { amount = it }, "Amount (₹). Use a minus sign to take money out.", number = false)
            DateField("Date", date) { if (it != null) date = it }
        }
    }
}

// ---------------------------------------------------------------- Lent and borrowed

@Composable
fun PeopleScreen(nav: NavController) {
    val app = app()
    val people by app.store.people.collectAsStateWithLifecycle()
    val txns by app.store.txns.collectAsStateWithLifecycle()
    val bal = personBalances(txns)
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Person?>(null) }

    Screen(
        "Lent & borrowed", onBack = { nav.popBackStack() },
        actions = { CircleButton(Icons.Filled.Add, "Add person", container = Color.White, tint = Lt.Ink) { adding = true } },
        bottomSpace = 40.dp,
    ) {
        item {
            val owedToMe = people.sumOf { (bal[it.id] ?: 0L).coerceAtLeast(0) }
            val iOwe = people.sumOf { (-(bal[it.id] ?: 0L)).coerceAtLeast(0) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigCard(Lt.Finance, Modifier.weight(1f), corner = 24.dp, padding = 16.dp) {
                    Text("Owed to you")
                    Text(money(owedToMe), style = MaterialTheme.typography.titleLarge)
                }
                BigCard(Lt.Cream, Modifier.weight(1f), corner = 24.dp, padding = 16.dp) {
                    Text("You owe")
                    Text(money(iOwe), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        if (people.isEmpty()) item { EmptyNote("Nobody yet. Tap + to add a person.") }
        items(people.size, key = { people[it].id }) { i ->
            val p = people[i]
            val b = bal[p.id] ?: 0L
            BigCard(Lt.Surface, corner = 24.dp, padding = 16.dp, onClick = { editing = p }) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        b > 0 -> "Owes you ${money(b)}"
                        b < 0 -> "You owe ${money(-b)}"
                        else -> "All settled"
                    },
                    color = if (b == 0L) Lt.Muted else Lt.Text,
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Lent" to "LENT", "Got back" to "RECEIVED_BACK", "Borrowed" to "BORROWED", "Paid back" to "PAID_BACK").forEach { (label, type) ->
                        Pill(label, onClick = { nav.navigate(Routes.txn(type = type, person = p.id)) })
                    }
                }
            }
        }
    }

    if (adding || editing != null) {
        val p = editing
        var name by remember(p?.id) { mutableStateOf(p?.name ?: "") }
        FormDialog(
            title = if (p == null) "New person" else "Edit person",
            onDismiss = { adding = false; editing = null },
            saveEnabled = name.isNotBlank(),
            onSave = { app.io { app.db.finance().save((p ?: Person(name = name)).copy(name = name.trim(), updatedAt = now())) } },
            onDelete = if (p != null) ({ app.io { app.db.finance().save(p.copy(deleted = true, updatedAt = now())) } }) else null,
        ) {
            Field(name, { name = it }, "Name")
        }
    }
}
