package com.example

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.navigation.DiscoverRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.MediaDetailRoute
import com.example.ui.navigation.SourcesRoute
import com.example.ui.screens.navigateToTopLevelDestination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TopLevelNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickingTopLevelIconFromMediaDetail_returnsToHomeDiscoverAndLibrary() {
        lateinit var navController: NavHostController

        composeRule.setContent {
            navController = rememberNavController()
            NavHost(
                navController = navController,
                startDestination = HomeRoute
            ) {
                composable<HomeRoute> { Text("Home Tab") }
                composable<DiscoverRoute> { Text("Discover Tab") }
                composable<LibraryRoute> { Text("Library Tab") }
                composable<SourcesRoute> { Text("Sources Tab") }
                composable<MediaDetailRoute> { Text("Media Detail Screen") }
            }
        }

        // 1. Home -> open title -> click Home icon -> returns to Home
        composeRule.onNodeWithText("Home Tab").assertIsDisplayed()
        composeRule.runOnIdle {
            navController.navigate(MediaDetailRoute("tt1", "movie", "Movie 1", ""))
        }
        composeRule.onNodeWithText("Media Detail Screen").assertIsDisplayed()
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, HomeRoute)
        }
        composeRule.onNodeWithText("Home Tab").assertIsDisplayed()

        // 2. Discover -> open title -> click Discover icon -> returns to Discover
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, DiscoverRoute)
        }
        composeRule.onNodeWithText("Discover Tab").assertIsDisplayed()
        composeRule.runOnIdle {
            navController.navigate(MediaDetailRoute("tt2", "movie", "Movie 2", ""))
        }
        composeRule.onNodeWithText("Media Detail Screen").assertIsDisplayed()
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, DiscoverRoute)
        }
        composeRule.onNodeWithText("Discover Tab").assertIsDisplayed()

        // 3. Library -> open title -> click Library icon -> returns to Library
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, LibraryRoute)
        }
        composeRule.onNodeWithText("Library Tab").assertIsDisplayed()
        composeRule.runOnIdle {
            navController.navigate(MediaDetailRoute("tt3", "series", "Show 3", ""))
        }
        composeRule.onNodeWithText("Media Detail Screen").assertIsDisplayed()
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, LibraryRoute)
        }
        composeRule.onNodeWithText("Library Tab").assertIsDisplayed()

        // 4. Discover -> open title -> click Home -> click Discover -> lands on Discover (not stale detail!)
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, DiscoverRoute)
        }
        composeRule.onNodeWithText("Discover Tab").assertIsDisplayed()
        composeRule.runOnIdle {
            navController.navigate(MediaDetailRoute("tt4", "movie", "Movie 4", ""))
        }
        composeRule.onNodeWithText("Media Detail Screen").assertIsDisplayed()
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, HomeRoute)
        }
        composeRule.onNodeWithText("Home Tab").assertIsDisplayed()
        composeRule.runOnIdle {
            navigateToTopLevelDestination(navController, DiscoverRoute)
        }
        composeRule.onNodeWithText("Discover Tab").assertIsDisplayed()
    }
}
