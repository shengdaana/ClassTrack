package io.github.introbird.classtrack.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.BuildConfig
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

data class OpenSourceLibrary(
    val id: String,
    val name: String,
    val artifact: String,
    val version: String,
    val license: String,
    val author: String,
    val description: String
)

object OpenSourceLibraries {
    val activeLibraries: List<OpenSourceLibrary> = listOf(
        OpenSourceLibrary(
            id = "jetpack_compose_ui",
            name = "Jetpack Compose & Material 3",
            artifact = "androidx.compose:compose-bom (ui, ui-graphics, material3, material-icons)",
            version = "BOM 2024.09.00",
            license = "Apache-2.0",
            author = "The Android Open Source Project",
            description = "Declarative UI toolkit, Material 3 components, and Material icon sets."
        ),
        OpenSourceLibrary(
            id = "androidx_activity_compose",
            name = "AndroidX Activity Compose",
            artifact = "androidx.activity:activity-compose",
            version = "1.10.1",
            license = "Apache-2.0",
            author = "The Android Open Source Project",
            description = "Compose integration for ComponentActivity, edge-to-edge, BackHandler, and system pickers."
        ),
        OpenSourceLibrary(
            id = "androidx_core_ktx",
            name = "AndroidX Core KTX",
            artifact = "androidx.core:core-ktx",
            version = "1.18.0",
            license = "Apache-2.0",
            author = "The Android Open Source Project",
            description = "Kotlin extensions for core Android framework and notification APIs."
        ),
        OpenSourceLibrary(
            id = "androidx_lifecycle",
            name = "AndroidX Lifecycle & ViewModel",
            artifact = "androidx.lifecycle:lifecycle-{runtime-ktx,runtime-compose,viewmodel-compose}",
            version = "2.8.7",
            license = "Apache-2.0",
            author = "The Android Open Source Project",
            description = "Lifecycle-aware StateFlow collection and ViewModel state management."
        ),
        OpenSourceLibrary(
            id = "androidx_room",
            name = "AndroidX Room",
            artifact = "androidx.room:room-{runtime,ktx,compiler}",
            version = "2.7.0",
            license = "Apache-2.0",
            author = "The Android Open Source Project",
            description = "Local SQLite object mapping, batched transactions, and schema migrations."
        ),
        OpenSourceLibrary(
            id = "kotlinx_coroutines",
            name = "Kotlinx Coroutines",
            artifact = "org.jetbrains.kotlinx:kotlinx-coroutines-{core,android}",
            version = "1.10.2",
            license = "Apache-2.0",
            author = "JetBrains s.r.o.",
            description = "Structured concurrency and asynchronous Flow pipelines for off-main-thread sync."
        ),
        OpenSourceLibrary(
            id = "kotlin_stdlib",
            name = "Kotlin Standard Library & Compose Plugin",
            artifact = "org.jetbrains.kotlin:kotlin-stdlib",
            version = "2.2.10",
            license = "Apache-2.0",
            author = "JetBrains s.r.o.",
            description = "Kotlin language runtime and Jetpack Compose compiler plugin."
        ),
        OpenSourceLibrary(
            id = "google_ksp",
            name = "Kotlin Symbol Processing (KSP)",
            artifact = "com.google.devtools.ksp",
            version = "2.3.5",
            license = "Apache-2.0",
            author = "Google LLC",
            description = "Compile-time annotation processor used to generate Room DAOs and schemas."
        )
    )
}

@Composable
fun OpenSourceLicencesScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    BackHandler(onBack = onNavigateBack)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("screen_open_source_licences"),
        color = theme.screenBg,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(theme.surfaceBg)
                    .clickable { onNavigateBack() }
                    .testTag("licences_back_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Settings",
                    tint = theme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = "Open-source licences",
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("licences_title")
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("licences_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "app_license_header") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = theme.surfaceBg,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_classtrack_gpl_header")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ClassTrack v${BuildConfig.VERSION_NAME}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(theme.practicalAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "GPL-3.0",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.practicalAccent
                                )
                            }
                        }
                        Text(
                            text = "Copyright (C) 2026 IntroBird. Released under the GNU General Public License v3.0. All third-party runtime libraries below are licensed permissively under Apache-2.0.",
                            fontSize = 12.5.sp,
                            color = theme.textSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            items(
                items = OpenSourceLibraries.activeLibraries,
                key = { it.id }
            ) { lib ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = theme.surfaceBg,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("licence_card_${lib.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lib.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(theme.lectureAccent.copy(alpha = if (theme.isDark) 0.22f else 0.12f))
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = lib.license,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.lectureAccent
                                )
                            }
                        }
                        Text(
                            text = "${lib.artifact} · ${lib.version}",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = theme.textSecondary
                        )
                        Text(
                            text = "${lib.description} (${lib.author})",
                            fontSize = 12.5.sp,
                            color = theme.textSecondary,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            item(key = "apache_summary_footer") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Apache License, Version 2.0: Licensed under the Apache License, Version 2.0. You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0.",
                    fontSize = 11.5.sp,
                    color = theme.textSecondary,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
        }
    }
}
