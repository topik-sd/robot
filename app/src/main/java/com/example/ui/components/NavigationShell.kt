package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BridgeConnectionState
import com.example.data.model.Mt5ConnectionStatus
import com.example.data.model.RobotMode
import com.example.data.model.RobotOnlineStatus
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.LossCrimsonBg
import com.example.ui.theme.LuminousGold
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatinumText
import com.example.ui.theme.SilverText
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SovereignGold

enum class BotDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    COMMAND("command", "Command", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_command"),
    ORDERS("orders", "Orders", Icons.Rounded.CandlestickChart, Icons.Outlined.CandlestickChart, "nav_orders"),
    MONITOR("monitor", "Audit", Icons.Rounded.QueryStats, Icons.Outlined.QueryStats, "nav_monitor"),
    BRIDGE("bridge", "Bridge", Icons.Rounded.Security, Icons.Outlined.Security, "nav_bridge")
}

@Composable
fun BotControlShell(
    currentRoute: String,
    onNavigate: (BotDestination) -> Unit,
    robotStatus: RobotOnlineStatus,
    robotMode: RobotMode,
    mt5Status: Mt5ConnectionStatus,
    connectionState: BridgeConnectionState,
    biometricLockEnabled: Boolean,
    onLockVault: () -> Unit,
    snackbarHostState: SnackbarHostState,
    content: @Composable () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(ObsidianElevated)
                        .border(1.dp, GraphiteBorder)
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    containerColor = ObsidianElevated
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    BotDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onNavigate(dest) },
                            modifier = Modifier.testTag(dest.testTag),
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = {
                                Text(
                                    text = dest.label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = LuminousGold,
                                selectedTextColor = LuminousGold,
                                indicatorColor = GoldContainer,
                                unselectedIconColor = SilverText,
                                unselectedTextColor = SlateMuted
                            )
                        )
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = ObsidianBlack,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            BotSnackbar(data.visuals.message)
                        }
                    },
                    topBar = {
                        BotTopHeaderBar(
                            robotStatus = robotStatus,
                            robotMode = robotMode,
                            mt5Status = mt5Status,
                            connectionState = connectionState,
                            biometricLockEnabled = biometricLockEnabled,
                            onLockVault = onLockVault,
                            applyStatusBarInsets = false
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        content()
                    }
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        BotSnackbar(data.visuals.message)
                    }
                },
                topBar = {
                    BotTopHeaderBar(
                        robotStatus = robotStatus,
                        robotMode = robotMode,
                        mt5Status = mt5Status,
                        connectionState = connectionState,
                        biometricLockEnabled = biometricLockEnabled,
                        onLockVault = onLockVault,
                        applyStatusBarInsets = true
                    )
                },
                bottomBar = {
                    Surface(
                        color = ObsidianElevated,
                        tonalElevation = 0.dp
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(GraphiteBorder)
                            )
                            NavigationBar(
                                containerColor = ObsidianElevated,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                BotDestination.entries.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { onNavigate(dest) },
                                        modifier = Modifier.testTag(dest.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = LuminousGold,
                                            selectedTextColor = LuminousGold,
                                            indicatorColor = GoldContainer,
                                            unselectedIconColor = SilverText,
                                            unselectedTextColor = SlateMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun BotTopHeaderBar(
    robotStatus: RobotOnlineStatus,
    robotMode: RobotMode,
    mt5Status: Mt5ConnectionStatus,
    connectionState: BridgeConnectionState,
    biometricLockEnabled: Boolean,
    onLockVault: () -> Unit,
    applyStatusBarInsets: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianElevated)
            .then(if (applyStatusBarInsets) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "BOT",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = PlatinumText
                    )
                    Text(
                        text = "CONTROL",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = SovereignGold
                    )
                }
                Text(
                    text = "TAILSCALE FASTAPI • MT5",
                    style = MonoTextStyles.MicroBadge,
                    color = SlateMuted
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BotStatusPill(
                    robotStatus = robotStatus,
                    robotMode = robotMode,
                    mt5Status = mt5Status,
                    connectionState = connectionState,
                    modifier = Modifier.testTag("top_status_pill")
                )
                if (biometricLockEnabled) {
                    IconButton(
                        onClick = onLockVault,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lock_vault_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Lock BotControl Vault",
                            tint = SovereignGold
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(GraphiteBorder)
        )
    }
}

@Composable
private fun BotSnackbar(message: String) {
    val isAlert = message.contains("error", ignoreCase = true) ||
        message.contains("gagal", ignoreCase = true) ||
        message.contains("ditolak", ignoreCase = true) ||
        message.contains("tidak dapat", ignoreCase = true) ||
        message.contains("blocked", ignoreCase = true)
    Snackbar(
        containerColor = if (isAlert) LossCrimsonBg else CharcoalSurface,
        contentColor = if (isAlert) LossCrimson else PlatinumText,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
