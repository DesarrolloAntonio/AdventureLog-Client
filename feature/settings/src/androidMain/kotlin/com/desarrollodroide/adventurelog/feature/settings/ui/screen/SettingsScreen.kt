package com.desarrollodroide.adventurelog.feature.settings.ui.screen

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.adventurelog.feature.ui.components.MaxContentWidth
import com.desarrollodroide.adventurelog.feature.ui.components.MaxDashboardWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import com.desarrollodroide.adventurelog.feature.settings.ui.components.DialogBadge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.filled.Logout
import com.desarrollodroide.adventurelog.feature.settings.platform.FEEDBACK_ADDRESS
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import com.desarrollodroide.adventurelog.core.constants.ADVENTURELOG_CLIENT_GITHUB_URL
import com.desarrollodroide.adventurelog.core.constants.ADVENTURELOG_GITHUB_URL
import com.desarrollodroide.adventurelog.core.constants.ThemeMode
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.adventurelog.feature.settings.ui.components.AboutSection
import com.desarrollodroide.adventurelog.feature.settings.ui.components.AppearanceGroup
import com.desarrollodroide.adventurelog.feature.settings.ui.components.EditProfileDialog
import com.desarrollodroide.adventurelog.feature.settings.ui.components.PreferencesGroup
import com.desarrollodroide.adventurelog.feature.settings.ui.components.PrivacyPolicyScreen
import com.desarrollodroide.adventurelog.feature.settings.ui.components.SignInGroup
import com.desarrollodroide.adventurelog.feature.settings.ui.components.StorageSection
import com.desarrollodroide.adventurelog.feature.settings.ui.components.TermsOfUseScreen
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.EmailsSectionState
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.ProfileForm
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.ProfileSectionState
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.StorageSectionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.compose.viewmodel.koinViewModel
import com.desarrollodroide.adventurelog.feature.ui.components.settings.SettingsRow
import com.desarrollodroide.adventurelog.feature.ui.components.settings.AccountHeader
import com.desarrollodroide.adventurelog.feature.ui.components.ContentColumn
import com.desarrollodroide.adventurelog.feature.settings.ui.components.VisitedRegionsCard
import com.desarrollodroide.adventurelog.feature.ui.components.snackbarPlace

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    onLogout: () -> Unit,
) {
    val viewModel = koinViewModel<SettingsViewModel>()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val emails by viewModel.emails.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val user by viewModel.user.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val dynamicColors by viewModel.useDynamicColors.collectAsStateWithLifecycle()
    val regionsRefreshing by viewModel.regionsRefreshing.collectAsStateWithLifecycle()
    val regionsMessage by viewModel.regionsMessage.collectAsStateWithLifecycle()
    val backupInProgress by viewModel.backupInProgress.collectAsStateWithLifecycle()
    val isChangingPassword by viewModel.isChangingPassword.collectAsStateWithLifecycle()

    SettingsContent(
        themeMode = themeMode,
        onThemeModeChanged = viewModel::setThemeMode,
        dynamicColors = dynamicColors,
        onDynamicColorsChanged = viewModel::setUseDynamicColors,
        serverUrl = viewModel.getServerUrl(),
        user = user,
        profile = profile,
        onChangeProfile = viewModel::updateProfile,
        onSaveIdentity = viewModel::saveIdentity,
        isChangingPassword = isChangingPassword,
        onChangePassword = viewModel::changePassword,
        emails = emails,
        onAddEmail = viewModel::addEmail,
        onVerifyEmail = viewModel::verifyEmail,
        onSetPrimaryEmail = viewModel::setPrimaryEmail,
        onRemoveEmail = viewModel::removeEmail,
        onReloadEmails = viewModel::loadEmails,
        storage = storage,
        onReloadStorage = viewModel::loadStorage,
        regionsRefreshing = regionsRefreshing,
        onRefreshRegions = viewModel::refreshVisitedRegions,
        backupInProgress = backupInProgress,
        onDownloadBackup = viewModel::downloadBackup,
        regionsMessage = regionsMessage,
        onRegionsMessageShown = viewModel::clearRegionsMessage,
        onLogout = onLogout,
        messages = viewModel.messages
    )
}

@Composable
fun SettingsContent(
    themeMode: ThemeMode,
    onThemeModeChanged: (ThemeMode) -> Unit,
    dynamicColors: Boolean,
    onDynamicColorsChanged: (Boolean) -> Unit,
    serverUrl: String,
    user: UserDetails?,
    profile: ProfileSectionState,
    onChangeProfile: ((ProfileForm) -> ProfileForm) -> Unit,
    onSaveIdentity: (username: String, firstName: String, lastName: String, onResult: (String?) -> Unit) -> Unit,
    isChangingPassword: Boolean,
    onChangePassword: (String, String, (String?) -> Unit) -> Unit,
    emails: EmailsSectionState,
    onAddEmail: (String) -> Unit,
    onVerifyEmail: (String) -> Unit,
    onSetPrimaryEmail: (String) -> Unit,
    onRemoveEmail: (String) -> Unit,
    onReloadEmails: () -> Unit,
    storage: StorageSectionState,
    onReloadStorage: () -> Unit,
    regionsRefreshing: Boolean = false,
    onRefreshRegions: () -> Unit = {},
    backupInProgress: Boolean = false,
    onDownloadBackup: () -> Unit = {},
    regionsMessage: String? = null,
    onRegionsMessageShown: () -> Unit = {},
    onLogout: () -> Unit,
    messages: Flow<String>,
) {
    val platformActions by PlatformActionsProvider.platformActions.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var editProfileOpen by remember { mutableStateOf(false) }
    var editProfileError by remember { mutableStateOf<String?>(null) }
    var legalPage by remember { mutableStateOf<LegalPage?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(messages) {
        messages.collect { snackbarHostState.showSnackbar(it) }
    }

    LaunchedEffect(regionsMessage) {
        regionsMessage?.let {
            snackbarHostState.showSnackbar(it)
            onRegionsMessageShown()
        }
    }

    val primaryEmail = emails.addresses.firstOrNull { it.primary }?.email
        ?: emails.addresses.firstOrNull()?.email
        ?: user?.email

    Box(modifier = Modifier.fillMaxSize()) {
    val account: @Composable () -> Unit = {
                    AccountHeader(
                        user = user,
                        primaryEmail = primaryEmail,
                        serverUrl = serverUrl,
                        onClick = { editProfileOpen = true }
                    )
    }
    val preferences: @Composable () -> Unit = {
                    PreferencesGroup(state = profile, onChange = onChangeProfile)
    }
    val appearance: @Composable () -> Unit = {
                    AppearanceGroup(
                        themeMode = themeMode,
                        onThemeModeChanged = onThemeModeChanged,
                        dynamicColors = dynamicColors,
                        onDynamicColorsChanged = onDynamicColorsChanged
                    )
    }
    val signIn: @Composable () -> Unit = {
                    SignInGroup(
                        hasPassword = user?.hasPassword ?: true,
                        isChangingPassword = isChangingPassword,
                        onChangePassword = onChangePassword,
                        emails = emails,
                        onAddEmail = onAddEmail,
                        onVerifyEmail = onVerifyEmail,
                        onSetPrimaryEmail = onSetPrimaryEmail,
                        onRemoveEmail = onRemoveEmail,
                        onRetryEmails = onReloadEmails
                    )
    }
    val yourData: @Composable () -> Unit = {
                    VisitedRegionsCard(
                        isRefreshing = regionsRefreshing,
                        onRefresh = onRefreshRegions,
                        isBackingUp = backupInProgress,
                        onDownloadBackup = onDownloadBackup
                    )
    }
    val storage: @Composable () -> Unit = {
                    StorageSection(state = storage, onRetry = onReloadStorage)
    }
    val about: @Composable () -> Unit = {
                    AboutSection(
                        user = user,
                        serverUrl = serverUrl,
                        appVersion = platformActions?.getAppVersion() ?: "",
                        onNavigateToServerGuide = {
                            platformActions?.openUrlInBrowser(ADVENTURELOG_GITHUB_URL)
                        },
                        onNavigateToSourceCode = {
                            platformActions?.openUrlInBrowser(ADVENTURELOG_CLIENT_GITHUB_URL)
                        },
                        onSendFeedbackEmail = {
                            if (platformActions?.sendFeedbackEmail() == false) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("No email app found. Write to $FEEDBACK_ADDRESS")
                                }
                            }
                        },
                        onNavigateToTermsOfUse = { legalPage = LegalPage.TERMS },
                        onNavigateToPrivacyPolicy = { legalPage = LegalPage.PRIVACY }
                    )
    }
    val signOut: @Composable () -> Unit = {
                    SignOutCard(onClick = { confirmLogout = true })
    }

    // On a wide window the sections stand in two columns under the account card - the canvas's
    // tablet Settings asks for its width to be used, and one column of 1000dp rows wasted it.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= 840.dp
        ContentColumn(maxWidth = if (twoColumns) MaxDashboardWidth else MaxContentWidth) {
            if (twoColumns) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    account()
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            preferences(); appearance(); signIn()
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            yourData(); storage(); about(); signOut()
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    item { account() }
                    item { preferences() }
                    item { appearance() }
                    item { signIn() }
                    item { yourData() }
                    item { storage() }
                    item { about() }
                    item { signOut() }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).snackbarPlace().padding(16.dp)
        )
    }

    if (editProfileOpen) {
        EditProfileDialog(
            initial = profile.form,
            isSaving = profile.isSaving,
            error = editProfileError,
            onDismiss = {
                editProfileOpen = false
                editProfileError = null
            },
            onConfirm = { username, firstName, lastName ->
                editProfileError = null
                onSaveIdentity(username, firstName, lastName) { refusal ->
                    if (refusal == null) editProfileOpen = false else editProfileError = refusal
                }
            }
        )
    }

    // Both pages already exist as full screens; showing them here keeps them one back-press away
    // instead of routing through the whole navigation graph for two static documents.
    legalPage?.let { page ->
        Dialog(
            onDismissRequest = { legalPage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            // Drawn edge to edge, the dialog's own window keeps the default light icons: on the
            // daylight page they vanish. Match them to the page, as the activity does.
            val view = LocalView.current
            val lightPage = MaterialTheme.colorScheme.background.luminance() > 0.5f
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { window ->
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = lightPage
                        isAppearanceLightNavigationBars = lightPage
                    }
                }
            }
            when (page) {
                LegalPage.TERMS -> TermsOfUseScreen(onBack = { legalPage = null })
                LegalPage.PRIVACY -> PrivacyPolicyScreen(onBack = { legalPage = null })
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            icon = {
                DialogBadge(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                )
            },
            title = { Text("Sign out?", textAlign = TextAlign.Center) },
            text = {
                Text(
                    "You will need your password to sign back in.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLogout = false
                        onLogout()
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Sign out")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
            }
        )
    }
}

/**
 * Signing out lived only behind the avatar menu. It belongs at the bottom of settings too - that
 * is the first place anyone looks for it - and on its own card, away from anything routine.
 */
@Composable
private fun SignOutCard(onClick: () -> Unit) {
    // A row in its own block, like the groups above: the icon in an error-tinted square and the
    // word in red, on the same card colour - red as a whole card shouted louder than it needs to.
    val scheme = MaterialTheme.colorScheme
    val card = if (scheme.background.luminance() < 0.5f) scheme.surfaceContainerLow else scheme.surfaceContainerLowest
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = card,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.Logout,
                    contentDescription = null,
                    tint = scheme.onErrorContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text("Sign out", style = MaterialTheme.typography.bodyLarge, color = scheme.error)
        }
    }
}

private enum class LegalPage { TERMS, PRIVACY }

// Previews
@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun SettingsScreenLightPreview() {
    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            SettingsPreviewContent(ThemeMode.LIGHT, dynamicColors = true)
        }
    }
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun SettingsScreenDarkPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            SettingsPreviewContent(ThemeMode.DARK, dynamicColors = false)
        }
    }
}

@Composable
private fun SettingsPreviewContent(mode: ThemeMode, dynamicColors: Boolean) {
    SettingsContent(
        themeMode = mode,
        onThemeModeChanged = {},
        dynamicColors = dynamicColors,
        onDynamicColorsChanged = {},
        serverUrl = "https://example-server.com",
        user = null,
        profile = ProfileSectionState(),
        onChangeProfile = {},
        onSaveIdentity = { _, _, _, _ -> },
        isChangingPassword = false,
        onChangePassword = { _, _, _ -> },
        emails = EmailsSectionState(isLoading = false),
        onAddEmail = {},
        onVerifyEmail = {},
        onSetPrimaryEmail = {},
        onRemoveEmail = {},
        onReloadEmails = {},
        storage = StorageSectionState(isLoading = false),
        onReloadStorage = {},
        onLogout = {},
        messages = emptyFlow()
    )
}
