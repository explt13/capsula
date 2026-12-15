package com.capsula.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.capsula.app.data.model.UserProfile
import com.capsula.app.domain.TimeFormatter
import com.capsula.app.ui.AppViewModelProvider
import com.capsula.app.ui.components.CapsulaBottomBar
import com.capsula.app.ui.components.EmptyState
import com.capsula.app.ui.components.ObserveAsEvents
import com.capsula.app.ui.navigation.TopLevelDestination
import com.capsula.app.ui.theme.CapsulaTheme
import com.capsula.app.work.SyncStatus
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    onNavigateToTab: (TopLevelDestination) -> Unit,
    viewModel: ProfileViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.messages) { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    ProfileContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSignIn = onSignIn,
        onSignUp = onSignUp,
        onRetry = viewModel::loadProfile,
        onUpdateName = viewModel::updateName,
        onSyncNow = viewModel::syncNow,
        onSignOut = viewModel::signOut,
        onNavigateToTab = onNavigateToTab,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    uiState: ProfileUiState,
    snackbarHostState: SnackbarHostState,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    onRetry: () -> Unit,
    onUpdateName: (String) -> String?,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onNavigateToTab: (TopLevelDestination) -> Unit,
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { TopAppBar(title = { Text("Profile") }) },
        bottomBar = { CapsulaBottomBar(selected = TopLevelDestination.PROFILE, onSelect = onNavigateToTab) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (uiState) {
                ProfileUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is ProfileUiState.Guest -> GuestContent(uiState, onSignIn = onSignIn, onSignUp = onSignUp)
                is ProfileUiState.SignedIn -> SignedInContent(
                    state = uiState,
                    onRetry = onRetry,
                    onUpdateName = onUpdateName,
                    onSyncNow = onSyncNow,
                    onSignOut = onSignOut,
                )
            }
        }
    }
}

// Гость: всё приложение работает, но без облака. Объясняем, что даёт аккаунт.
@Composable
private fun GuestContent(state: ProfileUiState.Guest, onSignIn: () -> Unit, onSignUp: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmptyState(
            emoji = "👤",
            title = "You're using Capsula as a guest",
            body = "You can write, seal and open capsules, but they are stored only on this phone. " +
                "If you lose the phone or reinstall the app, they are gone.",
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("With a free account", style = MaterialTheme.typography.titleMedium)
                Text("☁️  Cloud backup of every capsule")
                Text("📱  Your capsules on any phone you sign in on")
                Text("🔄  Changes made offline are synced automatically later")
                Text("👤  A profile with your backup status")
            }
        }
        if (state.accountsAvailable) {
            Button(onClick = onSignUp, modifier = Modifier.fillMaxWidth()) { Text("Create account") }
            OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
            Text(
                text = "Capsules you already wrote on this phone will be added to your account.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                text = "Accounts are not set up in this build (google-services.json is missing, see README).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SignedInContent(
    state: ProfileUiState.SignedIn,
    onRetry: () -> Unit,
    onUpdateName: (String) -> String?,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
) {
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var showNameDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (val load = state.profile) {
            ProfileLoad.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is ProfileLoad.Error -> EmptyState(
                emoji = "📡",
                title = "Couldn't load your profile",
                body = load.message,
                actionLabel = "Retry",
                onAction = onRetry,
            )
            is ProfileLoad.Success -> {
                ProfileHeader(profile = load.profile, onEditName = { showNameDialog = true })
                BackupCard(
                    profile = load.profile,
                    unsyncedCount = state.unsyncedCount,
                    syncStatus = state.syncStatus,
                    onSyncNow = onSyncNow,
                )
            }
        }

        OutlinedButton(onClick = { showSignOutDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Log out")
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Log out?") },
            text = {
                Text(
                    if (state.unsyncedCount > 0) {
                        "${state.unsyncedCount} capsule changes are not backed up yet and will be lost. " +
                            "Connect to the internet and wait for the sync to keep them."
                    } else {
                        "Your capsules are safe in the cloud and will be removed from this phone. " +
                            "Sign in again to get them back."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutDialog = false
                    onSignOut()
                }) { Text("Log out") }
            },
            dismissButton = { TextButton(onClick = { showSignOutDialog = false }) { Text("Cancel") } },
        )
    }

    val profile = (state.profile as? ProfileLoad.Success)?.profile
    if (showNameDialog && profile != null) {
        EditNameDialog(
            initialName = profile.name,
            onDismiss = { showNameDialog = false },
            onSave = { name ->
                val error = onUpdateName(name)
                if (error == null) showNameDialog = false
                error
            },
        )
    }
}

@Composable
private fun ProfileHeader(profile: UserProfile, onEditName: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // Аватар — первая буква имени.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = profile.name.firstOrNull()?.uppercase() ?: "?",
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleLarge)
                Text(profile.email, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Member since ${TimeFormatter.date(profile.memberSince)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEditName) {
                Icon(Icons.Filled.Edit, contentDescription = "Change name")
            }
        }
    }
}

@Composable
private fun BackupCard(profile: UserProfile, unsyncedCount: Int, syncStatus: SyncStatus, onSyncNow: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Cloud backup", style = MaterialTheme.typography.titleMedium)
            InfoRow("Capsules in the cloud", profile.capsulesInCloud.toString())
            InfoRow("Last sync", profile.lastSyncAt?.let { TimeFormatter.dateTime(it) } ?: "Never")
            InfoRow("Waiting to upload", unsyncedCount.toString())
            HorizontalDivider()
            Text(
                text = syncStatusText(syncStatus, unsyncedCount),
                style = MaterialTheme.typography.bodyMedium,
                color = if (syncStatus == SyncStatus.FAILED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            OutlinedButton(
                onClick = onSyncNow,
                enabled = syncStatus != SyncStatus.RUNNING,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sync now")
            }
        }
    }
}

private fun syncStatusText(status: SyncStatus, unsyncedCount: Int): String = when (status) {
    SyncStatus.RUNNING -> "Syncing…"
    SyncStatus.WAITING -> "Sync is waiting for an internet connection."
    SyncStatus.FAILED -> "The last sync failed. Check your connection and tap Sync now."
    SyncStatus.SUCCEEDED, SyncStatus.IDLE ->
        if (unsyncedCount == 0) "Everything is backed up." else "Some changes are not backed up yet."
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun EditNameDialog(initialName: String, onDismiss: () -> Unit, onSave: (String) -> String?) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your name") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
            )
        },
        confirmButton = { TextButton(onClick = { error = onSave(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Preview(showSystemUi = true)
@Composable
private fun SignedInPreview() {
    CapsulaTheme {
        ProfileContent(
            uiState = ProfileUiState.SignedIn(
                email = "you@example.com",
                profile = ProfileLoad.Success(
                    UserProfile(
                        name = "Your name",
                        email = "you@example.com",
                        memberSince = 1_700_000_000_000L,
                        lastSyncAt = 1_700_100_000_000L,
                        capsulesInCloud = 4,
                    ),
                ),
                unsyncedCount = 1,
                syncStatus = SyncStatus.WAITING,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSignIn = {},
            onSignUp = {},
            onRetry = {},
            onUpdateName = { null },
            onSyncNow = {},
            onSignOut = {},
            onNavigateToTab = {},
        )
    }
}

@Preview(showSystemUi = true)
@Composable
private fun GuestPreview() {
    CapsulaTheme {
        ProfileContent(
            uiState = ProfileUiState.Guest(accountsAvailable = true),
            snackbarHostState = remember { SnackbarHostState() },
            onSignIn = {},
            onSignUp = {},
            onRetry = {},
            onUpdateName = { null },
            onSyncNow = {},
            onSignOut = {},
            onNavigateToTab = {},
        )
    }
}
