package com.quranwords.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.quranwords.R
import com.quranwords.core.util.ReadingModePreference
import com.quranwords.ui.bookmarks.BookmarksRoute
import com.quranwords.ui.guide.MorphologyGuideScreen
import com.quranwords.ui.home.HomeRoute
import com.quranwords.ui.roots.RootsListRoute
import com.quranwords.ui.roots.detail.RootDetailRoute
import com.quranwords.ui.roots.word.WordAyatRoute
import com.quranwords.ui.search.SearchRoute
import com.quranwords.ui.setup.DatabaseSetupRoute
import com.quranwords.ui.settings.SettingsRoute
import com.quranwords.ui.surah.SurahIndexRoute
import com.quranwords.ui.surah.detail.SurahDetailRoute
import com.quranwords.ui.theme.AppMotion
import com.quranwords.ui.theme.AppTextSize
import com.quranwords.ui.update.AppUpdateFlowLauncher
import com.quranwords.ui.update.InAppUpdateHandler
data class BottomNavItem(
    val route: Any,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

private val bottomNavItems = listOf(
    BottomNavItem(Home, R.string.nav_home, Icons.Filled.Home, "nav_home"),
    BottomNavItem(SurahIndex, R.string.nav_surahs, Icons.AutoMirrored.Filled.MenuBook, "nav_surahs"),
    BottomNavItem(Roots, R.string.nav_roots, Icons.Filled.Eco, "nav_roots"),
    BottomNavItem(Search(), R.string.nav_search, Icons.Filled.Search, "nav_search"),
    BottomNavItem(Guide, R.string.nav_guide, Icons.Filled.Architecture, "nav_guide")
)

private fun NavDestination?.isTopLevelDestination(item: BottomNavItem): Boolean =
    this?.hasRoute(item.route::class) == true

@Composable
fun AppNavigation(
    updateFlowStarter: AppUpdateFlowLauncher,
    readingMode: Int = ReadingModePreference.DEFAULT,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    // Read once in composition and passed explicitly to the transition rules —
    // NavHost transition lambdas are not @Composable, so they must receive
    // layout facts as plain values (like readingMode).
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val showBottomBar = bottomNavItems.any { currentDestination.isTopLevelDestination(it) }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.testTag("main_bottom_nav")
                ) {
                    bottomNavItems.forEach { item ->
                        val selected = currentDestination.isTopLevelDestination(item)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(item.route) {
                                        popUpTo(Home::class) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelRes),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = AppTextSize.Small
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Home,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { AppMotion.navEnterTransition() },
                exitTransition = { AppMotion.navExitTransition() },
                popEnterTransition = { revealFromAdjacentSwitch(readingMode) },
                popExitTransition = { AppMotion.navPopExitTransition() }
            ) {
                composable<Home> {
                    HomeRoute(
                        onNavigateToSurahIndex = { navController.navigate(SurahIndex) },
                        onNavigateToSurahDetail = { surahId, ayah ->
                            navController.navigate(SurahDetail(surahId, ayah))
                        },
                        onNavigateToRoots = { navController.navigate(Roots) },
                        onNavigateToRootDetail = { rootId ->
                            navController.navigate(RootDetail(rootId))
                        },
                        onNavigateToSearch = { navController.navigate(Search(autoFocus = true)) },
                        onNavigateToGuide = { navController.navigate(Guide) },
                        onNavigateToSetup = { navController.navigate(Setup) },
                        onNavigateToBookmarks = { navController.navigate(Bookmarks) },
                        onOpenSettings = { navController.navigate(Settings) }
                    )
                }

                composable<SurahIndex> {
                    SurahIndexRoute(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToSurahDetail = { surahId, ayah ->
                            navController.navigate(SurahDetail(surahId, ayah))
                        }
                    )
                }

                composable<SurahDetail>(
                    enterTransition = { surahDetailEnter(readingMode, isRtl) },
                    exitTransition = { surahDetailExit(readingMode, isRtl) },
                    popEnterTransition = { surahDetailPopEnter(readingMode, isRtl) },
                    popExitTransition = { surahDetailPopExit(readingMode, isRtl) }
                ) { backStackEntry ->
                    val route: SurahDetail = backStackEntry.toRoute()
                    SurahDetailRoute(
                        surahId = route.surahId,
                        targetAyah = route.ayah,
                        enter = route.enter,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToAdjacentSurah = { targetSurahId, ayah, fromNext, initialImmersive ->
                            navController.navigate(
                                SurahDetail(
                                    surahId = targetSurahId,
                                    ayah = ayah,
                                    enter = if (fromNext) SurahEnter.FromNext else SurahEnter.FromPrev,
                                    initialImmersive = initialImmersive
                                )
                            ) {
                                // Adjacent switches replace the current entry, so
                                // back always returns to where reading started.
                                popUpTo<SurahDetail> { inclusive = true }
                            }
                        },
                        onNavigateToRootDetail = { rootId ->
                            navController.navigate(RootDetail(rootId))
                        }
                    )
                }

                composable<Roots> {
                    RootsListRoute(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToRootDetail = { rootId ->
                            navController.navigate(RootDetail(rootId))
                        }
                    )
                }

                composable<RootDetail> { backStackEntry ->
                    val route: RootDetail = backStackEntry.toRoute()
                    RootDetailRoute(
                        rootId = route.rootId,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToSurahDetail = { surahId, ayahNum ->
                            navController.navigate(SurahDetail(surahId, ayahNum))
                        },
                        onNavigateToWordAyat = { rId, wId ->
                            navController.navigate(WordAyat(rId, wId))
                        }
                    )
                }

                composable<WordAyat> { backStackEntry ->
                    val route: WordAyat = backStackEntry.toRoute()
                    WordAyatRoute(
                        rootId = route.rootId,
                        wordId = route.wordId,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToSurahDetail = { surahId, ayahNum ->
                            navController.navigate(SurahDetail(surahId, ayahNum))
                        }
                    )
                }

                composable<Search> { backStackEntry ->
                    val route: Search = backStackEntry.toRoute()
                    SearchRoute(
                        autoFocus = route.autoFocus,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToRootDetail = { rootId ->
                            navController.navigate(RootDetail(rootId))
                        },
                        onNavigateToSurahDetail = { surahId, ayahNum ->
                            navController.navigate(SurahDetail(surahId, ayahNum))
                        }
                    )
                }

                composable<Guide> {
                    MorphologyGuideScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<Setup> {
                    DatabaseSetupRoute(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<Settings> {
                    SettingsRoute(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<Bookmarks> {
                    BookmarksRoute(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToSurahDetail = { surahId, ayah ->
                            navController.navigate(SurahDetail(surahId, ayah))
                        }
                    )
                }
            }

            // Global in-app update banner (Decision #29): hosted once above the
            // NavHost so every screen sees the prompt.
            InAppUpdateHandler(
                updateFlowStarter = updateFlowStarter,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
