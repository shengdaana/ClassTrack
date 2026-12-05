# Contributing to ClassTrack

Thanks for helping improve **ClassTrack**!

## Development Setup

1. Install **JDK 21** and the Android SDK (compile/target SDK 36, minSdk 24).
2. Clone the repository:
   ```bash
   git clone https://github.com/shengdaana/ClassTrack.git
   cd ClassTrack
   ```
3. Run unit tests and debug builds locally:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ```

## Project Guidelines

- **Colors & Theming**: All UI colors belong exclusively in `app/src/main/java/io/github/introbird/classtrack/ui/theme/AppThemes.kt`. Never hardcode hex color values inside Composables.
- **Database Schema & Migrations**: Room schema export (`app/schemas/`) is enabled. Whenever `@Database` or `@Entity` classes change, increment the database version, implement a non-destructive `Migration`, commit the newly exported schema JSON, and add a `MigrationTestHelper` unit test. Never enable `fallbackToDestructiveMigration()`.
- **Accessibility & Layout**: Keep minimum `48dp` interactive touch targets, provide `contentDescription` on meaningful icons/images, and verify changes across all four built-in themes (`Classic Light`, `Classic Dark`, `Citrus Pop`, `Ocean Dusk`).
- **Pull Requests**: Open focused PRs against `main`, describe the user-facing change clearly, and confirm `:app:testDebugUnitTest` and `:app:assembleDebug` pass before submitting.

## License

By contributing to ClassTrack, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
