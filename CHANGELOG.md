# Changelog

All notable changes to Life Track are recorded here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.4.0] - 2026-12-28

Stage 4 of 4: custom trackers, links, weekly review, widget and steps.

### Added
- **Custom trackers:** track anything of your own as a number with a unit or as yes / no,
  with today's value, the last seven days, 30-day totals and a card on Home.
- **Links between items:** connect a transaction, task, project, investment or gym session
  to any other. A link shows on both items; a project adds up its linked expenses.
- **Weekly review:** one screen for a week (Sunday to Saturday) across every section,
  compared with the week before, with an optional reminder on Sunday morning.
- **Home-screen widget:** this budget month's spending, what is due today, and buttons
  that open the app on "new expense" or "new task".
- **Steps from Health Connect:** today's and this week's steps in Fitness, on Home and in
  the weekly review. Read-only, and only after you connect it.
- Tapping a SIP, maturity or weekly review notification opens the matching screen.
- CSV export now also writes tracker entries.

### Changed
- The database is now version 4. Existing data is kept when updating.
- New sections get their Home card automatically after an update.

## [0.3.0] - 2026-12-28

Stage 3 of 4: Investments and Projects.

### Added
- **Investments:** funds, stocks, deposits and other holdings. Log money invested,
  withdrawals and dividends; type in the current value to see gain and return.
- **SIP plans:** a monthly amount and day. A SIP that is due can be logged with one tap,
  which records the instalment and moves the plan to the next month.
- **Maturity dates** with an optional reminder on the day.
- Reminders for SIPs that are due and investments that mature.
- **Projects:** a name, deadline, notes and their own tasks with a progress bar.
  Project tasks also appear under Chores.
- Investments and Projects cards on Home, and both sections under More.
- CSV export now also writes investment entries.

### Changed
- The database is now version 3. Existing data is kept when updating.

## [0.2.0] - 2026-12-28

Stage 2 of 4: Fitness.

### Added
- **Gym sessions:** log sets with weight and reps and tick each one off. Every exercise
  shows what you did last time, and a typed weight fills the sets below it.
- **Routines:** saved lists of exercises with sets and reps. Starting a session from a
  routine prepares the sets with the weights from last time.
- **Exercise list:** 25 starter exercises grouped by muscle; add, rename or remove your own.
- **Walk log:** minutes, distance and steps, whichever you know.
- **History:** sessions and walks together, newest first.
- Fitness card on Home with this week's sessions and walking distance.
- Gym session and Walk in the "+" sheet.
- CSV export now also writes gym sets and walks.
- Unit tests, a build check on every push, and project documents (licence, architecture
  notes, contributing guide, security policy).

### Changed
- The database is now version 2. Existing data is kept when updating from 0.1.
- Changes typed quickly are now saved strictly in the order they were made.

### Fixed
- Amounts of one lakh and above are now always grouped the Indian way (₹1,23,456),
  regardless of the device's own number formatting.

## [0.1.0] - 2026-12-27

First version (stage 1 of 4).

### Added
- **Home:** one card per section, reorderable and hideable.
- **Finance:** accounts (cash, bank, credit card, wallet, loan), expenses, income,
  transfers, split transactions, categories with sub-categories, monthly budgets with a
  custom start day, savings goals, money lent and borrowed.
- **Chores:** repeating chores (on a schedule or counted from the day done), one-off
  tasks, daily habits with streaks, areas, priorities, checklists and history.
- **Reminders:** per-task reminders with Done and Snooze buttons, a morning summary,
  an evening reminder and quiet hours.
- **Privacy:** app lock with fingerprint or the phone's PIN, optional hidden amounts.
- **Backup:** weekly backup to a chosen folder, optional password encryption (AES-256),
  restore, and CSV export.

[Unreleased]: https://github.com/manjit-baishya-datascience/Track-Life/compare/v0.4.0...HEAD
[0.4.0]: https://github.com/manjit-baishya-datascience/Track-Life/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/manjit-baishya-datascience/Track-Life/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/manjit-baishya-datascience/Track-Life/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/manjit-baishya-datascience/Track-Life/releases/tag/v0.1.0
