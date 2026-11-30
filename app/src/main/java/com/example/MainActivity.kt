package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.security.BiometricAuthManager
import com.example.core.security.BiometricCapability
import com.example.data.model.RobotCommandType
import com.example.ui.components.BotControlShell
import com.example.ui.components.BotDestination
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.CommandCenterScreen
import com.example.ui.screens.ConnectionSecurityScreen
import com.example.ui.screens.PositionsOrdersScreen
import com.example.ui.screens.RobotMonitorAuditScreen
import com.example.ui.state.BotControlViewModel
import com.example.ui.theme.BotControlTheme

class MainActivity : FragmentActivity() {

    private val viewModel: BotControlViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BotControlTheme {
                BotControlApp(
                    activity = this,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshCapabilities(this)
    }
}

@Composable
private fun BotControlApp(
    activity: FragmentActivity,
    viewModel: BotControlViewModel
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val snapshot by viewModel.liveSnapshot.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val biometricCapability by viewModel.biometricCapability.collectAsStateWithLifecycle()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
    val isProcessingCommand by viewModel.isProcessingCommand.collectAsStateWithLifecycle()
    val connectionTestState by viewModel.connectionTestState.collectAsStateWithLifecycle()
    val feedbackBanner by viewModel.feedbackBanner.collectAsStateWithLifecycle()

    var vaultAuthError by remember { mutableStateOf<String?>(null) }

    val triggerUnlockPrompt: () -> Unit = {
        vaultAuthError = null
        BiometricAuthManager.authenticate(
            activity = activity,
            title = activity.getString(R.string.vault_title),
            subtitle = activity.getString(R.string.vault_subtitle),
            onSuccess = {
                vaultAuthError = null
                viewModel.unlockVault()
            },
            onError = { err ->
                vaultAuthError = err
            }
        )
    }

    if (!isVaultUnlocked && preferences.biometricLockEnabled) {
        BiometricLockScreen(
            capability = biometricCapability,
            authError = vaultAuthError,
            onAuthenticateClick = triggerUnlockPrompt,
            onContinueWithoutBiometrics = { viewModel.unlockVault() }
        )
    } else {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: BotDestination.COMMAND.route
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(feedbackBanner) {
            feedbackBanner?.let { banner ->
                snackbarHostState.showSnackbar(banner.message)
                viewModel.dismissBanner()
            }
        }

        val runWithCriticalBiometricGuard: (() -> Unit) -> Unit = { action ->
            val requiresPrompt = preferences.biometricForCriticalActions &&
                biometricCapability is BiometricCapability.Ready
            if (requiresPrompt) {
                BiometricAuthManager.authenticate(
                    activity = activity,
                    title = activity.getString(R.string.vault_action_confirm_title),
                    subtitle = activity.getString(R.string.vault_action_confirm_subtitle),
                    onSuccess = action,
                    onError = { err ->
                        viewModel.showFeedback(err, isError = true)
                    }
                )
            } else {
                action()
            }
        }

        val navigateTo: (BotDestination) -> Unit = { destination ->
            navController.navigate(destination.route) {
                popUpTo(navController.graph.startDestinationId) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BotControlShell(
            currentRoute = currentRoute,
            onNavigate = navigateTo,
            robotStatus = snapshot.robotStatus.robotStatus,
            robotMode = snapshot.robotStatus.robotMode,
            mt5Status = snapshot.account.mt5Status,
            connectionState = snapshot.connectionState,
            biometricLockEnabled = preferences.biometricLockEnabled,
            onLockVault = { viewModel.lockVaultIfEnabled() },
            snackbarHostState = snackbarHostState
        ) {
            NavHost(
                navController = navController,
                startDestination = BotDestination.COMMAND.route
            ) {
                composable(BotDestination.COMMAND.route) {
                    CommandCenterScreen(
                        snapshot = snapshot,
                        isProcessingCommand = isProcessingCommand,
                        onRobotCommand = { command ->
                            if (command == RobotCommandType.EMERGENCY || command == RobotCommandType.STOP) {
                                runWithCriticalBiometricGuard { viewModel.executeRobotCommand(command) }
                            } else {
                                viewModel.executeRobotCommand(command)
                            }
                        },
                        onBlockedCommandTap = { msg ->
                            viewModel.showFeedback(msg, isError = true)
                        },
                        onRefreshBridge = { viewModel.refreshBridgeNow() },
                        onOpenBridgeSettings = { navigateTo(BotDestination.BRIDGE) },
                        onOpenOrdersTab = { navigateTo(BotDestination.ORDERS) }
                    )
                }

                composable(BotDestination.ORDERS.route) {
                    PositionsOrdersScreen(
                        snapshot = snapshot,
                        isProcessingCommand = isProcessingCommand,
                        onClosePosition = { ticket ->
                            runWithCriticalBiometricGuard { viewModel.closePosition(ticket) }
                        },
                        onCloseAllPositions = {
                            runWithCriticalBiometricGuard {
                                viewModel.executeRobotCommand(RobotCommandType.CLOSE_ALL)
                            }
                        }
                    )
                }

                composable(BotDestination.MONITOR.route) {
                    RobotMonitorAuditScreen(snapshot = snapshot)
                }

                composable(BotDestination.BRIDGE.route) {
                    ConnectionSecurityScreen(
                        preferences = preferences,
                        biometricCapability = biometricCapability,
                        hasNotificationPermission = hasNotificationPermission,
                        connectionTestState = connectionTestState,
                        onSaveConnection = { url, token -> viewModel.saveConnectionConfig(url, token) },
                        onTestConnection = { url, token -> viewModel.testConnection(url, token) },
                        onUpdateSecurity = { lock, critical ->
                            viewModel.updateSecuritySettings(lock, critical)
                        },
                        onUpdateNotifications = { master, fills, closes, health ->
                            viewModel.updateNotificationSettings(master, fills, closes, health)
                        },
                        onNotificationPermissionResult = { granted ->
                            viewModel.updateNotificationPermission(granted)
                        },
                        onSendTestNotification = { viewModel.sendTestNotification() },
                        onUpdatePollingInterval = { sec -> viewModel.updatePollingInterval(sec) }
                    )
                }
            }
        }
    }
}
