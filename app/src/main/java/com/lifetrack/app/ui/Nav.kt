package com.lifetrack.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lifetrack.app.ui.chores.ChoresScreen
import com.lifetrack.app.ui.chores.TaskEditScreen
import com.lifetrack.app.ui.components.BigCard
import com.lifetrack.app.ui.components.CircleButton
import com.lifetrack.app.ui.components.Label
import com.lifetrack.app.ui.finance.AccountEditScreen
import com.lifetrack.app.ui.finance.AccountsScreen
import com.lifetrack.app.ui.finance.BudgetsScreen
import com.lifetrack.app.ui.finance.CategoriesScreen
import com.lifetrack.app.ui.finance.FinanceScreen
import com.lifetrack.app.ui.finance.GoalsScreen
import com.lifetrack.app.ui.finance.PeopleScreen
import com.lifetrack.app.ui.finance.TxnEditScreen
import com.lifetrack.app.ui.finance.TxnListScreen
import com.lifetrack.app.ui.fitness.FitnessScreen
import com.lifetrack.app.ui.fitness.HealthInfoScreen
import com.lifetrack.app.ui.fitness.RoutineEditScreen
import com.lifetrack.app.ui.fitness.StartWorkoutScreen
import com.lifetrack.app.ui.fitness.WalkEditScreen
import com.lifetrack.app.ui.fitness.WorkoutScreen
import com.lifetrack.app.ui.home.HomeScreen
import com.lifetrack.app.ui.invest.InvestmentScreen
import com.lifetrack.app.ui.invest.InvestmentsScreen
import com.lifetrack.app.ui.more.BackupScreen
import com.lifetrack.app.ui.more.ComingSoonScreen
import com.lifetrack.app.ui.more.HomeCardsScreen
import com.lifetrack.app.ui.more.MoreScreen
import com.lifetrack.app.ui.more.SettingsScreen
import com.lifetrack.app.ui.projects.ProjectScreen
import com.lifetrack.app.ui.projects.ProjectsScreen
import com.lifetrack.app.ui.review.ReviewScreen
import com.lifetrack.app.ui.trackers.TrackerScreen
import com.lifetrack.app.ui.trackers.TrackersScreen
import com.lifetrack.app.ui.theme.Lt

/** Names of all screens. "txn?id=..." means the screen can receive extra information. */
object Routes {
    const val HOME = "home"
    const val FINANCE = "finance"
    const val FITNESS = "fitness"
    const val CHORES = "chores"
    const val MORE = "more"
    val tabs = listOf(HOME, FINANCE, FITNESS, CHORES, MORE)

    const val TXNS = "txns"
    const val ACCOUNTS = "accounts"
    const val BUDGETS = "budgets"
    const val CATEGORIES = "categories"
    const val GOALS = "goals"
    const val PEOPLE = "people"
    const val SETTINGS = "settings"
    const val BACKUP = "backup"
    const val HOME_CARDS = "homeCards"
    const val START_WORKOUT = "startWorkout"
    const val INVESTMENTS = "investments"
    const val PROJECTS = "projects"
    const val TRACKERS = "trackers"
    const val REVIEW = "review"
    const val HEALTH_INFO = "healthInfo"

    private fun withQuery(base: String, vararg parts: String?): String {
        val q = parts.filterNotNull()
        return if (q.isEmpty()) base else base + "?" + q.joinToString("&")
    }

    fun txn(id: String? = null, type: String? = null, person: String? = null) =
        withQuery("txn", id?.let { "id=$it" }, type?.let { "type=$it" }, person?.let { "person=$it" })

    fun account(id: String? = null) = "account" + (id?.let { "?id=$it" } ?: "")
    fun task(id: String? = null, kind: String? = null, project: String? = null) =
        withQuery("task", id?.let { "id=$it" }, kind?.let { "kind=$it" }, project?.let { "project=$it" })

    fun investment(id: String) = "investment/$id"
    fun project(id: String) = "project/$id"
    fun tracker(id: String) = "tracker/$id"

    fun workout(id: String) = "workout/$id"
    fun routine(id: String? = null) = "routine" + (id?.let { "?id=$it" } ?: "")
    fun walk(id: String? = null) = "walk" + (id?.let { "?id=$it" } ?: "")

    fun soon(name: String) = "soon/$name"
}

/** Switches between the main tabs without piling screens on top of each other. */
fun NavController.tab(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun optional(name: String) = navArgument(name) { type = NavType.StringType; nullable = true; defaultValue = null }

private fun NavGraphBuilder.screens(nav: NavController) {
    val back: () -> Unit = { nav.popBackStack() }
    composable(Routes.HOME) { HomeScreen(nav) }
    composable(Routes.FINANCE) { FinanceScreen(nav) }
    composable(Routes.FITNESS) { FitnessScreen(nav) }
    composable(Routes.CHORES) { ChoresScreen(nav) }
    composable(Routes.MORE) { MoreScreen(nav) }

    composable(Routes.TXNS) { TxnListScreen(nav) }
    composable(
        "txn?id={id}&type={type}&person={person}",
        arguments = listOf(optional("id"), optional("type"), optional("person")),
    ) {
        val a = it.arguments
        TxnEditScreen(a?.getString("id"), a?.getString("type"), a?.getString("person"), nav)
    }
    composable(Routes.ACCOUNTS) { AccountsScreen(nav) }
    composable("account?id={id}", arguments = listOf(optional("id"))) {
        AccountEditScreen(it.arguments?.getString("id"), back)
    }
    composable(Routes.BUDGETS) { BudgetsScreen(back) }
    composable(Routes.CATEGORIES) { CategoriesScreen(back) }
    composable(Routes.GOALS) { GoalsScreen(back) }
    composable(Routes.PEOPLE) { PeopleScreen(nav) }

    composable("task?id={id}&kind={kind}&project={project}", arguments = listOf(optional("id"), optional("kind"), optional("project"))) {
        TaskEditScreen(it.arguments?.getString("id"), it.arguments?.getString("kind"), back, it.arguments?.getString("project"), nav)
    }

    composable(Routes.INVESTMENTS) { InvestmentsScreen(nav) }
    composable("investment/{id}") { InvestmentScreen(it.arguments?.getString("id") ?: "", nav) }
    composable(Routes.PROJECTS) { ProjectsScreen(nav) }
    composable("project/{id}") { ProjectScreen(it.arguments?.getString("id") ?: "", nav) }

    composable(Routes.START_WORKOUT) { StartWorkoutScreen(nav) }
    composable("workout/{id}") { WorkoutScreen(it.arguments?.getString("id") ?: "", nav) }
    composable("routine?id={id}", arguments = listOf(optional("id"))) {
        RoutineEditScreen(it.arguments?.getString("id"), back)
    }
    composable("walk?id={id}", arguments = listOf(optional("id"))) {
        WalkEditScreen(it.arguments?.getString("id"), back)
    }

    composable(Routes.TRACKERS) { TrackersScreen(nav) }
    composable("tracker/{id}") { TrackerScreen(it.arguments?.getString("id") ?: "", back) }
    composable(Routes.REVIEW) { ReviewScreen(back) }
    composable(Routes.HEALTH_INFO) { HealthInfoScreen(back) }

    composable(Routes.SETTINGS) { SettingsScreen(nav) }
    composable(Routes.BACKUP) { BackupScreen(back) }
    composable(Routes.HOME_CARDS) { HomeCardsScreen(back) }
    composable("soon/{name}") {
        val name = it.arguments?.getString("name") ?: ""
        ComingSoonScreen(name, "$name is planned for a later stage.", Lt.Cream, back)
    }
}

/**
 * [openRoute] is a screen to jump to straight away, set when the app is opened from the
 * widget or a notification. [onOpened] is called once that has happened.
 */
@Composable
fun AppNav(openRoute: String? = null, onOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    LaunchedEffect(openRoute) {
        if (openRoute != null) {
            if (openRoute in Routes.tabs) nav.tab(openRoute) else nav.navigate(openRoute) { launchSingleTop = true }
            onOpened()
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var addOpen by remember { mutableStateOf(false) }

    AskNotificationPermission()

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            enterTransition = { fadeIn(tween(160)) },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(160)) },
            popExitTransition = { fadeOut(tween(160)) },
        ) { screens(nav) }

        if (route in Routes.tabs) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircleButton(Icons.Filled.Add, "Add", container = Color.White, tint = Lt.Ink, size = 60.dp) { addOpen = true }
                BottomBar(route) { nav.tab(it) }
            }
        }
    }

    if (addOpen) AddSheet(onDismiss = { addOpen = false }) { nav.navigate(it) }
}

/** The floating pill at the bottom with the five main tabs. */
@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(Lt.Surface).padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarItem(Routes.HOME, current, onSelect, icon = Icons.Filled.Home)
        BarItem(Routes.FINANCE, current, onSelect, glyph = "₹")
        BarItem(Routes.FITNESS, current, onSelect, icon = Icons.Filled.Favorite)
        BarItem(Routes.CHORES, current, onSelect, icon = Icons.Filled.CheckCircle)
        BarItem(Routes.MORE, current, onSelect, icon = Icons.Filled.Menu)
    }
}

@Composable
private fun BarItem(route: String, current: String?, onSelect: (String) -> Unit, icon: ImageVector? = null, glyph: String? = null) {
    val selected = route == current
    val tint = if (selected) Lt.Ink else Lt.Muted
    Box(
        Modifier.size(54.dp).clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable { onSelect(route) },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription = route, tint = tint, modifier = Modifier.size(24.dp))
        if (glyph != null) Text(glyph, color = tint, style = MaterialTheme.typography.titleLarge)
    }
}

/** The sheet behind the round "+" button: add anything from anywhere. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(onDismiss: () -> Unit, go: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Lt.Bg) {
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Label("Money")
            AddRow(Lt.Finance, listOf("Expense" to Routes.txn(type = "EXPENSE"), "Income" to Routes.txn(type = "INCOME"), "Transfer" to Routes.txn(type = "TRANSFER"))) { onDismiss(); go(it) }
            Label("Fitness")
            AddRow(Lt.Fitness, listOf("Gym session" to Routes.START_WORKOUT, "Walk" to Routes.walk())) { onDismiss(); go(it) }
            Label("To do")
            AddRow(Lt.Chores, listOf("Chore" to Routes.task(kind = "CHORE"), "Task" to Routes.task(kind = "TASK"), "Habit" to Routes.task(kind = "HABIT"))) { onDismiss(); go(it) }
        }
    }
}

@Composable
private fun AddRow(color: Color, items: List<Pair<String, String>>, go: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (label, route) ->
            BigCard(color, Modifier.weight(1f), corner = 24.dp, padding = 18.dp, onClick = { go(route) }) {
                Text("+", style = MaterialTheme.typography.headlineMedium)
                Text(label, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Android 13 and newer need permission before the app may show notifications. */
@Composable
private fun AskNotificationPermission() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
