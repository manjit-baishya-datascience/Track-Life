# Changelog

All notable changes to Life Track are recorded here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Unit tests for money formatting, budget periods, balances, lent/borrowed totals,
  repeat intervals and habit streaks.
- Continuous integration: every push runs the tests and builds the app.
- Project documents: licence, changelog, architecture notes, contributing guide,
  security policy, issue and pull request templates.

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

[Unreleased]: https://github.com/manjit-baishya-datascience/Track-Life/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/manjit-baishya-datascience/Track-Life/releases/tag/v0.1.0
