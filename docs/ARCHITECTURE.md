# Architecture

Life Track is a single-module Android app written in Kotlin with Jetpack Compose.
It is deliberately small and direct so that it stays easy to read and change.

## The big picture

```
Screens (ui/*)  ──reads──▶  Store (live copy of every table)  ◀──flows──  Room database
      │                                                                        ▲
      └────────────── writes through the DAOs (app.io { ... }) ───────────────┘
```

- **`App`** is created once at start. It owns the database, the settings, the `Store`
  and a background scope for writes.
- **`Store`** keeps every table in memory as a `StateFlow`. Screens collect these flows,
  so they redraw by themselves whenever the data changes. The data set of one person is
  small, which makes this simpler than per-screen queries.
- **Screens** are plain composable functions. They read from the `Store`, hold their own
  form state, and write through the DAOs. There is no dependency injection framework and
  no ViewModel layer.
- **Calculations** (balances, spending, streaks, budget periods, formatting) are pure
  functions in `data/Calc.kt` and `util/Format.kt`, covered by unit tests.

## Packages

| Package | Responsibility |
|---|---|
| `data` | Room entities, DAOs, the database, settings (DataStore), `Store`, calculations |
| `ui/theme` | Colours and typography |
| `ui/components` | Shared composables: cards, pills, fields, pickers, the screen frame |
| `ui/home`, `ui/finance`, `ui/chores`, `ui/fitness`, `ui/invest`, `ui/projects`, `ui/trackers`, `ui/review`, `ui/more` | One package per section |
| `ui/Nav.kt` | Routes, the navigation graph, the bottom bar and the add sheet |
| `ui/links` | The "Linked" block that any item screen can show |
| `reminders` | Alarm scheduling and notifications |
| `widget` | The home-screen widget, drawn with RemoteViews |
| `health` | Reads daily step totals from Health Connect into the `daily_steps` table |
| `backup` | Backup, restore, CSV export and the weekly backup worker |
| `util` | Money, date and time formatting |

## Data rules

- **Money** is stored in paise as `Long`. No floating point.
- **Dates** are stored as epoch days (`Long`); times as minutes after midnight (`Int`).
- **Ids** are UUID strings, so rows created on different devices can never collide.
- **Soft delete:** main rows carry `createdAt`, `updatedAt` and `deleted`. Rows are marked
  deleted rather than removed, which keeps a later sync feature possible. Child rows
  (transaction splits, checklist steps) are replaced together with their parent.
- **Account balances are never stored.** They are computed from the opening balance and
  the transactions, so they cannot drift.
- **Weights** are stored in grams and **distances** in metres, as whole numbers.
- **Schema versions** are exported to `app/schemas`. Changing a table means raising the
  database version and adding a migration.

## Reminders

Reminders use a single alarm. `Reminders.schedule` works out the next moment something
needs announcing (a task, a habit, a SIP instalment, a maturity date, the morning summary or the evening reminder) and sets
one exact alarm for it. When it rings, `Reminders.check` announces everything that became
due since the last check, records the time, and schedules the next alarm. The alarm is
re-created after a restart of the phone and whenever tasks or reminder settings change.

## Opening a screen from outside

The widget's buttons and some notifications start `MainActivity` with a `route` extra.
The activity hands it to `AppNav`, which navigates there once the app is unlocked.

## Links

A row in `links` joins two items by kind and id, and is read from both ends, so a link
made on a project also shows on the transaction. `LinksBlock` is the shared UI for it.

## Backup

A backup is a copy of the SQLite file, written through the Storage Access Framework to a
folder the user picked. With a password it is encrypted with AES-256-GCM, using a key
derived with PBKDF2 (HMAC-SHA256, 120,000 rounds) and a random salt. Restore replaces the
database file and restarts the app.

## Adding a section

1. Add entities and a DAO in `data`, register them in `AppDb`, raise the version and add
   a migration.
2. Expose the new tables in `Store`.
3. Add a package under `ui` with the screens, and routes in `ui/Nav.kt`.
4. Add a card for it in `ui/home/HomeScreen.kt` and a key in `Sections`.
