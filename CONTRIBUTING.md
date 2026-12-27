# Contributing

Life Track is a personal project, but issues and pull requests are welcome.

## Getting set up

1. Install Java 21 and the Android SDK (platform 37).
2. Create `local.properties` with the path to your SDK (see the README).
3. Build and test:

   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```

## Guidelines

- **Keep it offline.** The app has no internet permission, and that is a feature.
- **Calculations live in `data/Calc.kt` and `util/Format.kt`** as plain functions,
  and every change there needs a unit test in `app/src/test`.
- **Database changes** raise the version in `data/AppDb.kt` and add a migration, so
  existing data survives. Commit the new schema file in `app/schemas`.
- **Look and feel:** flat colour cards, no shadows, no illustrations. Colours come from
  `ui/theme/Theme.kt`; shared pieces come from `ui/components/Components.kt`.
- **Comments** explain why, in plain words. The code should stay readable for a beginner.

## Commits and pull requests

- One topic per pull request, with a short description of what changed and how you tested it.
- Add a line under "Unreleased" in `CHANGELOG.md` for anything a user would notice.
- The CI check (tests and build) must pass.
