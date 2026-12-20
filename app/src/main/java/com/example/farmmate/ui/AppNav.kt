package com.example.farmmate.ui

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.farmmate.R
import com.example.farmmate.ui.customers.CustomerAccountScreen
import com.example.farmmate.ui.customers.CustomerEditScreen
import com.example.farmmate.ui.customers.CustomersScreen
import com.example.farmmate.ui.dashboard.DashboardScreen
import com.example.farmmate.ui.deliveries.DeliveriesScreen
import com.example.farmmate.ui.deliveries.DeliveryEntryScreen
import com.example.farmmate.ui.payments.PaymentEntryScreen
import com.example.farmmate.ui.payments.PaymentsScreen
import com.example.farmmate.ui.quick.QuickRecordScreen
import com.example.farmmate.ui.reports.ReportsScreen
import com.example.farmmate.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val DELIVERIES = "deliveries"
    const val CUSTOMERS = "customers"
    const val PAYMENTS = "payments"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val QUICK = "quick"
    const val DELIVERY_ENTRY = "delivery_entry"
    const val CUSTOMER_EDIT = "customer_edit"
    const val CUSTOMER_ACCOUNT = "customer_account"
    const val PAYMENT_ENTRY = "payment_entry"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.nav_home, Icons.Filled.Home),
    Tab(Routes.DELIVERIES, R.string.nav_deliveries, Icons.Filled.LocalShipping),
    Tab(Routes.CUSTOMERS, R.string.nav_customers, Icons.Filled.People),
    Tab(Routes.PAYMENTS, R.string.nav_payments, Icons.Filled.Payments),
    Tab(Routes.REPORTS, R.string.nav_reports, Icons.Filled.BarChart),
)

/** A navigation argument that may be missing, such as the id when creating a new record. */
private fun optionalArg(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun AppNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = {
                                Text(
                                    stringResource(t.label),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { pad ->
        // Inner screens own their top bars and insets, so only the bottom bar padding is applied here.
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(bottom = pad.calculateBottomPadding()),
        ) {
            composable(Routes.HOME) {
                DashboardScreen(
                    onRecordDelivery = { nav.navigate(Routes.DELIVERY_ENTRY) },
                    onQuickRecord = { nav.navigate(Routes.QUICK) },
                    onOpenDelivery = { nav.navigate("${Routes.DELIVERY_ENTRY}?id=$it") },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onAddCustomer = { nav.navigate(Routes.CUSTOMER_EDIT) },
                    onRecordPayment = { nav.navigate(Routes.PAYMENT_ENTRY) },
                    onOpenReports = { nav.navigate(Routes.REPORTS) },
                )
            }
            composable(Routes.DELIVERIES) {
                DeliveriesScreen(
                    onAdd = { nav.navigate(Routes.DELIVERY_ENTRY) },
                    onOpen = { nav.navigate("${Routes.DELIVERY_ENTRY}?id=$it") },
                )
            }
            composable(Routes.CUSTOMERS) {
                CustomersScreen(
                    onAdd = { nav.navigate(Routes.CUSTOMER_EDIT) },
                    // Tapping a customer opens their account and statement; editing is from there.
                    onOpen = { nav.navigate("${Routes.CUSTOMER_ACCOUNT}/$it") },
                    onEdit = { nav.navigate("${Routes.CUSTOMER_EDIT}?id=$it") },
                )
            }
            composable(Routes.PAYMENTS) {
                PaymentsScreen(onAdd = { nav.navigate(Routes.PAYMENT_ENTRY) })
            }
            composable(Routes.REPORTS) {
                ReportsScreen(
                    onEditCustomer = { nav.navigate("${Routes.CUSTOMER_EDIT}?id=$it") }
                )
            }
            composable(Routes.SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }) }

            composable(Routes.QUICK) {
                QuickRecordScreen(
                    onBack = { nav.popBackStack() },
                    onEditDelivery = { nav.navigate("${Routes.DELIVERY_ENTRY}?id=$it") },
                )
            }
            composable("${Routes.DELIVERY_ENTRY}?id={id}", arguments = listOf(optionalArg("id"))) {
                DeliveryEntryScreen(onDone = { nav.popBackStack() })
            }
            composable("${Routes.CUSTOMER_EDIT}?id={id}", arguments = listOf(optionalArg("id"))) {
                CustomerEditScreen(
                    onDone = { nav.popBackStack() },
                    // The account page of a deleted customer would be empty, so go back to the list.
                    onDeleted = { nav.popBackStack(Routes.CUSTOMERS, inclusive = false) },
                )
            }
            composable(
                "${Routes.CUSTOMER_ACCOUNT}/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) {
                CustomerAccountScreen(
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("${Routes.CUSTOMER_EDIT}?id=$it") },
                    onRecordPayment = { nav.navigate("${Routes.PAYMENT_ENTRY}?customerId=$it") },
                )
            }
            composable(
                "${Routes.PAYMENT_ENTRY}?customerId={customerId}",
                arguments = listOf(optionalArg("customerId"))
            ) {
                PaymentEntryScreen(onDone = { nav.popBackStack() })
            }
        }
    }
}