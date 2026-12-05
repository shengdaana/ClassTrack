# Third-Party Dependencies

All runtime libraries shipped in ClassTrack are open-source packages from Google (AndroidX / Android Open Source Project) and JetBrains, with no proprietary analytics, crash-reporting, or advertising SDKs (`dependenciesInfo` blocks are disabled in `app/build.gradle.kts` for reproducible F-Droid builds).

## Runtime Libraries

| Library | Artifact | Version | License |
|---|---|---|---|
| Jetpack Compose & Material 3 | `androidx.compose:compose-bom` (`ui`, `ui-graphics`, `material3`, `material-icons-core`, `material-icons-extended`) | `2024.09.00` | Apache-2.0 |
| AndroidX Activity Compose | `androidx.activity:activity-compose` | `1.10.1` | Apache-2.0 |
| AndroidX Core KTX | `androidx.core:core-ktx` | `1.18.0` | Apache-2.0 |
| AndroidX Lifecycle & ViewModel | `androidx.lifecycle:lifecycle-{runtime-ktx,runtime-compose,viewmodel-compose}` | `2.8.7` | Apache-2.0 |
| AndroidX Room | `androidx.room:room-{runtime,ktx}` | `2.7.0` | Apache-2.0 |
| Kotlinx Coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-{core,android}` | `1.10.2` | Apache-2.0 |
| Kotlin Standard Library | `org.jetbrains.kotlin:kotlin-stdlib` | `2.2.10` | Apache-2.0 |

## Build & Test Tooling

| Tool / Library | Artifact | Version | License |
|---|---|---|---|
| Android Gradle Plugin | `com.android.application` | `9.1.1` | Apache-2.0 |
| Compose Compiler Gradle Plugin | `org.jetbrains.kotlin.plugin.compose` | `2.2.10` | Apache-2.0 |
| Kotlin Symbol Processing (KSP) | `com.google.devtools.ksp` + `androidx.room:room-compiler` | `2.3.5` / `2.7.0` | Apache-2.0 |
| JUnit & AndroidX Test | `junit:junit`, `androidx.test:core`, `androidx.test.ext:junit`, `androidx.test:runner`, `androidx.test.espresso:espresso-core` | `4.13.2` / `1.6.1` / `1.3.0` / `1.6.2` / `3.7.0` | EPL-1.0 / Apache-2.0 |
| Compose UI Test & Coroutines Test | `androidx.compose.ui:ui-test-{junit4,manifest}`, `org.jetbrains.kotlinx:kotlinx-coroutines-test` | BOM `2024.09.00` / `1.10.2` | Apache-2.0 |
| Room Testing | `androidx.room:room-testing` | `2.7.0` | Apache-2.0 |
| Robolectric | `org.robolectric:robolectric` | `4.16.1` | MIT |
