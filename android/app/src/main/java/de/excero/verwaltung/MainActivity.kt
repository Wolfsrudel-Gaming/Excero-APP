package de.excero.verwaltung

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.excero.verwaltung.ui.BaustelleDetailScreen
import de.excero.verwaltung.ui.BaustellenScreen
import de.excero.verwaltung.ui.BuchungenScreen
import de.excero.verwaltung.ui.ExceroTheme
import de.excero.verwaltung.ui.HomeScreen
import de.excero.verwaltung.ui.LagerScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExceroTheme {
                AppRoot()
            }
        }
    }
}

private data class TabEintrag(val route: String, val titel: String, val icon: @Composable () -> Unit)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val tabs = listOf(
        TabEintrag("home", "Übersicht") { Icon(Icons.Outlined.Home, null) },
        TabEintrag("lager", "Lager") { Icon(Icons.Outlined.Inventory2, null) },
        TabEintrag("baustellen", "Baustellen") { Icon(Icons.Outlined.Construction, null) },
    )
    val backStack by nav.currentBackStackEntryAsState()
    val aktuelleRoute = backStack?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = aktuelleRoute == tab.route ||
                            (tab.route == "baustellen" && aktuelleRoute?.startsWith("baustelle/") == true) ||
                            (tab.route == "lager" && aktuelleRoute == "buchungen"),
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = tab.icon,
                        label = { Text(tab.titel) },
                    )
                }
            }
        }
    ) { innen ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(innen),
        ) {
            composable("home") { HomeScreen(nav) }
            composable("lager") { LagerScreen(nav) }
            composable("buchungen") { BuchungenScreen(nav) }
            composable("baustellen") { BaustellenScreen(nav) }
            composable("baustelle/{id}") { eintrag ->
                val id = eintrag.arguments?.getString("id")?.toLongOrNull() ?: 0L
                BaustelleDetailScreen(nav, id)
            }
        }
    }
}
