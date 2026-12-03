package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.calendar.CalendarScreen
import com.example.ui.camera.CameraScreen
import com.example.ui.components.StartupBackupDialog
import com.example.ui.gallery.GalleryScreen
import com.example.ui.lock.AppLockScreen
import com.example.ui.notes.NotesScreen
import com.example.ui.profile.BabyProfileScreen
import com.example.ui.profile.ProfileDashboardScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.BalyaTheme
import com.example.ui.track.TrackScreen
import com.example.viewmodel.BalyaViewModel
import kotlinx.coroutines.flow.collectLatest

object BalyaRoutes {
    const val ROUTE_NOTES = "notes"
    const val ROUTE_GALLERY = "gallery"
    const val ROUTE_CAMERA = "camera"
    const val ROUTE_TRACK = "track"
    const val ROUTE_CALENDAR = "calendar"
    const val ROUTE_PROFILE = "profile"
    const val ROUTE_BABY_PROFILE = "baby_profile"
    const val ROUTE_SETTINGS = "settings"
}

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val PrimaryTabs = listOf(
    NavTabItem(BalyaRoutes.ROUTE_NOTES, R.string.nav_notes, Icons.Rounded.MenuBook, Icons.Outlined.MenuBook),
    NavTabItem(BalyaRoutes.ROUTE_GALLERY, R.string.nav_gallery, Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary),
    NavTabItem(BalyaRoutes.ROUTE_TRACK, R.string.nav_track, Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    NavTabItem(BalyaRoutes.ROUTE_CALENDAR, R.string.nav_calendar, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth)
)

@Composable
fun BalyaApp(viewModel: BalyaViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val safBackupState by viewModel.safBackupState.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()

    var startupPromptShown by rememberSaveable { mutableStateOf(false) }
    var showStartupBackupDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isLocked, safBackupState.promptBackupOnOpen) {
        if (!isLocked && !startupPromptShown) {
            startupPromptShown = true
            if (safBackupState.promptBackupOnOpen) {
                showStartupBackupDialog = true
            }
        }
    }

    BalyaTheme(
        themeMode = settings.themeMode,
        accentColorArgb = settings.themeAccentArgb
    ) {
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: BalyaRoutes.ROUTE_NOTES

        LaunchedEffect(Unit) {
            viewModel.snackbarMessage.collectLatest { message ->
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Short
                )
            }
        }

        fun navigateTopLevel(route: String) {
            if (route == BalyaRoutes.ROUTE_CAMERA) {
                navController.navigate(BalyaRoutes.ROUTE_CAMERA) {
                    launchSingleTop = true
                }
                return
            }
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val showPrimaryChrome = currentRoute in setOf(
            BalyaRoutes.ROUTE_NOTES,
            BalyaRoutes.ROUTE_GALLERY,
            BalyaRoutes.ROUTE_TRACK,
            BalyaRoutes.ROUTE_CALENDAR
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedWidth = maxWidth >= 700.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Tablet / Foldable NavigationRail
                if (isExpandedWidth && showPrimaryChrome) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Spacer(Modifier.height(12.dp))
                        PrimaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = BalyaRoutes.ROUTE_NOTES,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(BalyaRoutes.ROUTE_NOTES) {
                            NotesScreen(
                                viewModel = viewModel,
                                onOpenProfile = { navController.navigate(BalyaRoutes.ROUTE_PROFILE) },
                                onOpenSettings = { navController.navigate(BalyaRoutes.ROUTE_SETTINGS) }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_GALLERY) {
                            GalleryScreen(
                                viewModel = viewModel,
                                onOpenProfile = { navController.navigate(BalyaRoutes.ROUTE_PROFILE) },
                                onOpenCamera = { navigateTopLevel(BalyaRoutes.ROUTE_CAMERA) },
                                onOpenSettings = { navController.navigate(BalyaRoutes.ROUTE_SETTINGS) }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_CAMERA) {
                            CameraScreen(
                                viewModel = viewModel,
                                onOpenGallery = { navigateTopLevel(BalyaRoutes.ROUTE_GALLERY) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_TRACK) {
                            TrackScreen(
                                viewModel = viewModel,
                                onOpenProfile = { navController.navigate(BalyaRoutes.ROUTE_PROFILE) },
                                onOpenSettings = { navController.navigate(BalyaRoutes.ROUTE_SETTINGS) }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_CALENDAR) {
                            CalendarScreen(
                                viewModel = viewModel,
                                onOpenProfile = { navController.navigate(BalyaRoutes.ROUTE_PROFILE) },
                                onOpenSettings = { navController.navigate(BalyaRoutes.ROUTE_SETTINGS) }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_PROFILE) {
                            ProfileDashboardScreen(
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onEditBabyProfile = { navController.navigate(BalyaRoutes.ROUTE_BABY_PROFILE) },
                                onOpenGallery = { navigateTopLevel(BalyaRoutes.ROUTE_GALLERY) },
                                onOpenNotes = { navigateTopLevel(BalyaRoutes.ROUTE_NOTES) },
                                onOpenMeasure = {
                                    viewModel.selectTrackTab("MEASURE")
                                    navigateTopLevel(BalyaRoutes.ROUTE_TRACK)
                                },
                                onOpenTrackVaccines = {
                                    viewModel.selectTrackTab("VACCINES")
                                    navigateTopLevel(BalyaRoutes.ROUTE_TRACK)
                                },
                                onOpenTrackMedicines = {
                                    viewModel.selectTrackTab("MEDICINES")
                                    navigateTopLevel(BalyaRoutes.ROUTE_TRACK)
                                },
                                onOpenCalendar = { navigateTopLevel(BalyaRoutes.ROUTE_CALENDAR) }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_BABY_PROFILE) {
                            BabyProfileScreen(
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(BalyaRoutes.ROUTE_SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }

                    // Bottom Navigation Bar with Prominent Central Camera Button (Compact / Medium screens)
                    if (!isExpandedWidth && showPrimaryChrome) {
                        BalyaBottomBar(
                            currentRoute = currentRoute,
                            onSelectRoute = { navigateTopLevel(it) },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // Snackbar Host positioned above bottom bar
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = if (showPrimaryChrome && !isExpandedWidth) 92.dp else 16.dp)
                    )
                }
            }

            // PIN / Biometric App Lock Overlay
            if (isLocked) {
                AppLockScreen(
                    securityManager = viewModel.repository.securityManager,
                    biometricEnabled = settings.biometricEnabled,
                    babyName = profile.name,
                    onUnlocked = { viewModel.unlockApp() }
                )
            }

            // Once-per-app-open Backup Prompt Dialog
            if (showStartupBackupDialog && !isLocked) {
                StartupBackupDialog(
                    backupState = safBackupState,
                    viewModel = viewModel,
                    onDismiss = { showStartupBackupDialog = false }
                )
            }
        }
    }
}

@Composable
private fun BalyaBottomBar(
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.97f),
        tonalElevation = 3.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrimaryTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val label = stringResource(tab.labelRes)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectRoute(tab.route) }
                        .padding(vertical = 4.dp)
                        .testTag("bottom_nav_${tab.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = label,
                            tint = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
