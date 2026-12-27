# Life Track

[![Build](https://github.com/manjit-baishya-datascience/Track-Life/actions/workflows/build.yml/badge.svg)](https://github.com/manjit-baishya-datascience/Track-Life/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
![Android 8+](https://img.shields.io/badge/Android-8%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)

A personal Android app to track your life in one place: money, chores, habits, fitness,
investments, projects and anything else you want to track. It works fully offline, has no ads and no account,
and the app does not even ask for internet permission.

| Home | Finance | Chores | Fitness |
|---|---|---|---|
| ![Home](docs/screenshots/home.png) | ![Finance](docs/screenshots/finance.png) | ![Chores](docs/screenshots/chores.png) | ![Fitness](docs/screenshots/fitness.png) |

| Investments | Projects |
|---|---|
| <img src="docs/screenshots/investments.png" width="260"> | <img src="docs/screenshots/projects.png" width="260"> |

## What it does (version 0.4)

- **Home:** one big card per section; reorder or hide them.
- **Finance:** accounts (cash, bank, credit card, wallet, loan), expenses, income and transfers,
  split transactions, categories, monthly budgets with a custom start day, savings goals,
  money lent and borrowed.
- **Chores:** repeating chores, one-off tasks and daily habits with streaks, areas, priorities,
  checklists, history, and reminders with Done and Snooze buttons.
- **Fitness:** gym sessions with sets, reps and weight, routines that remember last time's
  weights, an exercise list, a walk log and a combined history.
- **Investments:** holdings with money invested, withdrawals and dividends, gain and return
  from a value you type in, monthly SIP plans with one-tap logging, maturity reminders.
- **Projects:** goals with their own tasks, notes, a deadline and a progress bar.
- **Trackers:** your own numbers or yes / no items, with weekly and 30-day totals.
- **Links:** connect a transaction, task, project, investment or gym session to any other.
- **Weekly review:** how the week went across every section, with a Sunday reminder.
- **Widget:** spending and what is due on the home screen, with quick-add buttons.
- **Steps:** read from Health Connect, if you choose to connect it.
- **Privacy:** app lock with fingerprint or phone PIN, optional hidden amounts.
- **Backup:** weekly backup to a folder you choose (optionally encrypted with a password),
  restore, and CSV export for Excel.

## Roadmap

| Stage | Contents | Status |
|---|---|---|
| 1 | Home, Finance, Chores and habits, app lock, backup, CSV export | Done |
| 2 | Fitness: gym sessions, routines, exercise list, walk log, history | Done |
| 3 | Investments (funds, entries, SIP plans) and Projects (tasks, notes, deadline) | Done |
| 4 | Custom trackers, widget, links between items, weekly review, steps from Health Connect | Done |

## Build it

You need Java 21 and the Android SDK (platform 37). Then, in PowerShell in this folder:

```powershell
.\build.ps1
```

The app file is written to `dist\LifeTrack-<version>.apk`. With a phone connected by USB and
USB debugging turned on, this builds and installs in one go:

```powershell
.\build.ps1 -Install
```

`local.properties` (the path to your Android SDK) is not in the repository. Create it with one line:

```
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

The app runs on Android 8 and newer.

## Test it

The calculations (money formatting, budget periods, balances, streaks) have unit tests:

```powershell
.\gradlew.bat testDebugUnitTest
```

Every push to GitHub also runs these tests and builds the app; see the Actions tab.

## Project layout

| Path | What is in it |
|---|---|
| `app/src/main/java/com/lifetrack/app/data` | The database: tables (`Entities.kt`), queries (`Daos.kt`), settings (`Prefs.kt`), calculations (`Calc.kt`) |
| `app/src/main/java/com/lifetrack/app/ui/theme` | All colours and text sizes (`Theme.kt`) |
| `app/src/main/java/com/lifetrack/app/ui/components` | Shared building blocks: cards, pills, buttons, input boxes |
| `app/src/main/java/com/lifetrack/app/ui/home` | Home screen |
| `app/src/main/java/com/lifetrack/app/ui/finance` | Finance screens |
| `app/src/main/java/com/lifetrack/app/ui/chores` | Chores, tasks and habits |
| `app/src/main/java/com/lifetrack/app/ui/fitness` | Gym sessions, routines, exercises and walks |
| `app/src/main/java/com/lifetrack/app/ui/invest` | Investments, entries and SIP plans |
| `app/src/main/java/com/lifetrack/app/ui/projects` | Projects |
| `app/src/main/java/com/lifetrack/app/ui/trackers` | Custom trackers |
| `app/src/main/java/com/lifetrack/app/ui/links` | The "Linked" block shared by several screens |
| `app/src/main/java/com/lifetrack/app/ui/review` | Weekly review |
| `app/src/main/java/com/lifetrack/app/widget` | The home-screen widget |
| `app/src/main/java/com/lifetrack/app/health` | Reading steps from Health Connect |
| `app/src/main/java/com/lifetrack/app/ui/more` | More, Settings, Backup, Home cards |
| `app/src/main/java/com/lifetrack/app/ui/Nav.kt` | The list of screens, the bottom bar and the "+" sheet |
| `app/src/main/java/com/lifetrack/app/reminders` | Notifications for chores, habits, morning and evening |
| `app/src/main/java/com/lifetrack/app/backup` | Backup, restore and CSV export |
| `app/src/test` | Unit tests for the calculations |
| `app/schemas` | A record of the database structure for each version, used for safe upgrades |
| `gradle/libs.versions.toml` | Versions of the libraries the app uses |
| `docs` | Architecture notes and the screenshots used in this README |
| `.github` | Automatic build checks, dependency updates, issue and pull request templates |

## Built with

Kotlin, Jetpack Compose (Material 3), Room, DataStore, WorkManager, AndroidX Biometric and Health Connect.

## How the data is stored

- One database file on the phone. Nothing leaves the phone unless you copy a backup yourself.
- Money is stored in paise (whole numbers), dates as day numbers.
- Every row has an id, created/updated times and a "deleted" marker, so sync can be added later.
- When a table changes in a later version, the database version in `AppDb.kt` goes up by one
  and a migration is added, so existing data is kept.

## More documents

- [CHANGELOG.md](CHANGELOG.md): what changed in each version
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): how the app is put together
- [CONTRIBUTING.md](CONTRIBUTING.md): how to set up and propose changes
- [SECURITY.md](SECURITY.md): how data is protected and how to report a problem

## Licence

[MIT](LICENSE)
