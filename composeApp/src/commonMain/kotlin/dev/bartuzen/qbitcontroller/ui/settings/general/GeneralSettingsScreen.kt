package dev.bartuzen.qbitcontroller.ui.settings.general

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bartuzen.qbitcontroller.data.TrafficStats
import dev.bartuzen.qbitcontroller.generated.BuildConfig
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionError
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionTestState
import dev.bartuzen.qbitcontroller.model.JellyfinLoginState
import dev.bartuzen.qbitcontroller.preferences.ListPreference
import dev.bartuzen.qbitcontroller.preferences.ListPreferenceType
import dev.bartuzen.qbitcontroller.preferences.LocalPreferenceTheme
import dev.bartuzen.qbitcontroller.preferences.Preference
import dev.bartuzen.qbitcontroller.preferences.PreferenceCategory
import dev.bartuzen.qbitcontroller.preferences.SwitchPreference
import dev.bartuzen.qbitcontroller.preferences.TextFieldPreference
import dev.bartuzen.qbitcontroller.ui.components.Dialog
import dev.bartuzen.qbitcontroller.ui.theme.LocalCustomColors
import dev.bartuzen.qbitcontroller.utils.Platform
import dev.bartuzen.qbitcontroller.utils.areNotificationsEnabled
import dev.bartuzen.qbitcontroller.utils.currentPlatform
import dev.bartuzen.qbitcontroller.utils.stringResource
import dev.bartuzen.qbitcontroller.utils.topAppBarColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.koin.compose.viewmodel.koinViewModel
import qbitcontroller.composeapp.generated.resources.Res
import qbitcontroller.composeapp.generated.resources.dialog_cancel
import qbitcontroller.composeapp.generated.resources.error_invalid_interval_optional
import qbitcontroller.composeapp.generated.resources.settings_category_general
import qbitcontroller.composeapp.generated.resources.settings_category_jellyfin
import qbitcontroller.composeapp.generated.resources.settings_check_updates
import qbitcontroller.composeapp.generated.resources.settings_disabled
import qbitcontroller.composeapp.generated.resources.settings_enable_torrent_swipe_actions
import qbitcontroller.composeapp.generated.resources.settings_hide_server_urls
import qbitcontroller.composeapp.generated.resources.settings_hide_server_urls_desc
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_api_key
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_api_key_placeholder
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_configured
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_configured_user
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_duplicate_check_enabled
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_duplicate_check_enabled_desc
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login_action
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login_desc
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login_dialog_desc
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login_password
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login_signed_in
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_login_username
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_not_configured
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_server_url
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_server_url_placeholder
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_connection
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_connection_desc
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_cannot_connect
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_empty_api_key
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_empty_url
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_empty_username
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_forbidden
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_http
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_invalid_api_key
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_invalid_credentials
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_invalid_url
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_no_internet
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_not_found
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_ssl
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_timeout
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_unexpected_response
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_unknown
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_error_unknown_host
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_failed
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_failed_title
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_success
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_success_user
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_success_with_info
import qbitcontroller.composeapp.generated.resources.settings_jellyfin_test_testing
import qbitcontroller.composeapp.generated.resources.settings_notification_check_interval
import qbitcontroller.composeapp.generated.resources.settings_notification_check_interval_description
import qbitcontroller.composeapp.generated.resources.settings_remember_last_selected_server
import qbitcontroller.composeapp.generated.resources.settings_traffic_stats_in_list
import qbitcontroller.composeapp.generated.resources.settings_traffic_stats_in_list_complete
import qbitcontroller.composeapp.generated.resources.settings_traffic_stats_in_list_none
import qbitcontroller.composeapp.generated.resources.settings_traffic_stats_in_list_session
import qbitcontroller.composeapp.generated.resources.settings_traffic_stats_in_list_total

@Composable
fun GeneralSettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GeneralSettingsViewModel = koinViewModel(),
) {
    val listState = rememberLazyListState()
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.settings_category_general),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
                colors = listState.topAppBarColors(),
            )
        },
    ) { innerPadding ->
        val areNotificationsEnabled = areNotificationsEnabled()
        LazyColumn(
            state = listState,
            contentPadding = innerPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                val rememberLastSelectedServer by viewModel.rememberLastSelectedServer.flow.collectAsStateWithLifecycle()
                SwitchPreference(
                    value = rememberLastSelectedServer,
                    onValueChange = { viewModel.rememberLastSelectedServer.value = it },
                    title = { Text(text = stringResource(Res.string.settings_remember_last_selected_server)) },
                )
            }

            item {
                val hideServerUrls by viewModel.hideServerUrls.flow.collectAsStateWithLifecycle()
                SwitchPreference(
                    value = hideServerUrls,
                    onValueChange = { viewModel.hideServerUrls.value = it },
                    title = { Text(text = stringResource(Res.string.settings_hide_server_urls)) },
                    summary = { Text(text = stringResource(Res.string.settings_hide_server_urls_desc)) },
                )
            }

            if (areNotificationsEnabled != null) {
                item {
                    val notificationCheckInterval by viewModel.notificationCheckInterval.flow.collectAsStateWithLifecycle()
                    var error by rememberSaveable { mutableStateOf<Pair<StringResource, Array<Any>>?>(null) }
                    TextFieldPreference(
                        value = notificationCheckInterval,
                        onValueChange = { viewModel.notificationCheckInterval.value = it },
                        textToValue = { text ->
                            val number = text.toIntOrNull()
                            when {
                                text.isBlank() -> 0
                                number in 15..(24 * 60) -> number
                                else -> {
                                    error = Res.string.error_invalid_interval_optional to arrayOf(15, 24 * 60, 0)
                                    null
                                }
                            }
                        },
                        valueToText = { if (it == 0) "" else it.toString() },
                        title = { Text(text = stringResource(Res.string.settings_notification_check_interval)) },
                        summary = {
                            Text(
                                text = if (notificationCheckInterval == 0) {
                                    stringResource(Res.string.settings_disabled)
                                } else {
                                    pluralStringResource(
                                        Res.plurals.settings_notification_check_interval_description,
                                        notificationCheckInterval,
                                        notificationCheckInterval,
                                    )
                                },
                            )
                        },
                        textField = { value, onValueChange, onOk ->
                            OutlinedTextField(
                                value = value,
                                onValueChange = {
                                    if (it.text.all { it.isDigit() }) {
                                        onValueChange(it)
                                        if (it.text != value.text) {
                                            error = null
                                        }
                                    }
                                },
                                isError = error != null,
                                supportingText = error?.let { { Text(stringResource(it.first, *it.second)) } },
                                keyboardActions = KeyboardActions { onOk() },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(),
                            )
                        },
                        onDialogStateChange = { error = null },
                        enabled = areNotificationsEnabled,
                    )
                }
            }

            item {
                val swipeActionsEnabled by viewModel.areTorrentSwipeActionsEnabled.flow.collectAsStateWithLifecycle()
                SwitchPreference(
                    value = swipeActionsEnabled,
                    onValueChange = { viewModel.areTorrentSwipeActionsEnabled.value = it },
                    title = { Text(text = stringResource(Res.string.settings_enable_torrent_swipe_actions)) },
                )
            }

            item {
                val trafficStatsInList by viewModel.trafficStatsInList.flow.collectAsStateWithLifecycle()
                val trafficNoneString = stringResource(Res.string.settings_traffic_stats_in_list_none)
                val trafficTotalString = stringResource(Res.string.settings_traffic_stats_in_list_total)
                val trafficSessionString = stringResource(Res.string.settings_traffic_stats_in_list_session)
                val trafficCompleteString = stringResource(Res.string.settings_traffic_stats_in_list_complete)

                ListPreference(
                    value = trafficStatsInList,
                    onValueChange = { viewModel.trafficStatsInList.value = it },
                    values = listOf(
                        TrafficStats.NONE,
                        TrafficStats.TOTAL,
                        TrafficStats.SESSION,
                        TrafficStats.COMPLETE,
                    ),
                    title = { Text(text = stringResource(Res.string.settings_traffic_stats_in_list)) },
                    valueToText = { trafficStatsInList ->
                        AnnotatedString(
                            when (trafficStatsInList) {
                                TrafficStats.NONE -> trafficNoneString
                                TrafficStats.TOTAL -> trafficTotalString
                                TrafficStats.SESSION -> trafficSessionString
                                TrafficStats.COMPLETE -> trafficCompleteString
                            },
                        )
                    },
                    summary = {
                        Text(
                            text = when (trafficStatsInList) {
                                TrafficStats.NONE -> trafficNoneString
                                TrafficStats.TOTAL -> trafficTotalString
                                TrafficStats.SESSION -> trafficSessionString
                                TrafficStats.COMPLETE -> trafficCompleteString
                            },
                        )
                    },
                    type = ListPreferenceType.DropdownMenu,
                )
            }

            if (BuildConfig.EnableUpdateChecker && currentPlatform is Platform.Desktop) {
                item {
                    val checkUpdates by viewModel.checkUpdates.flow.collectAsStateWithLifecycle()
                    SwitchPreference(
                        value = checkUpdates,
                        onValueChange = { checked -> viewModel.checkUpdates.value = checked },
                        title = { Text(text = stringResource(Res.string.settings_check_updates)) },
                    )
                }
            }

            item {
                DefaultMagnetHandlerPreference()
            }

            item {
                PreferenceCategory(
                    title = { Text(text = stringResource(Res.string.settings_category_jellyfin)) },
                )
            }

            item {
                val duplicateCheckEnabled by viewModel.jellyfinDuplicateCheckEnabled.flow.collectAsStateWithLifecycle()
                SwitchPreference(
                    value = duplicateCheckEnabled,
                    onValueChange = { viewModel.jellyfinDuplicateCheckEnabled.value = it },
                    title = { Text(text = stringResource(Res.string.settings_jellyfin_duplicate_check_enabled)) },
                    summary = {
                        Text(text = stringResource(Res.string.settings_jellyfin_duplicate_check_enabled_desc))
                    },
                )
            }

            item {
                val jellyfinServerUrl by viewModel.jellyfinServerUrl.flow.collectAsStateWithLifecycle()
                TextFieldPreference(
                    value = jellyfinServerUrl,
                    onValueChange = {
                        viewModel.jellyfinServerUrl.value = it
                        viewModel.resetJellyfinConnectionTest()
                    },
                    textToValue = { it.trim() },
                    title = { Text(text = stringResource(Res.string.settings_jellyfin_server_url)) },
                    summary = {
                        Text(
                            text = jellyfinServerUrl.ifBlank {
                                stringResource(Res.string.settings_jellyfin_not_configured)
                            },
                        )
                    },
                    textField = { value, onValueChange, onOk ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = onValueChange,
                            placeholder = {
                                Text(text = stringResource(Res.string.settings_jellyfin_server_url_placeholder))
                            },
                            keyboardActions = KeyboardActions { onOk() },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            }

            item {
                val jellyfinApiKey by viewModel.jellyfinApiKey.flow.collectAsStateWithLifecycle()
                val jellyfinUsername by viewModel.jellyfinUsername.flow.collectAsStateWithLifecycle()
                val loginState by viewModel.jellyfinLoginState.collectAsStateWithLifecycle()
                var showLoginDialog by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(loginState) {
                    if (loginState is JellyfinLoginState.Success) {
                        showLoginDialog = false
                        viewModel.resetJellyfinLoginState()
                    }
                }

                if (showLoginDialog) {
                    var usernameInput by rememberSaveable { mutableStateOf(jellyfinUsername) }
                    var passwordInput by rememberSaveable { mutableStateOf("") }
                    val isLoggingIn = loginState is JellyfinLoginState.LoggingIn

                    Dialog(
                        onDismissRequest = {
                            if (!isLoggingIn) {
                                showLoginDialog = false
                                viewModel.resetJellyfinLoginState()
                            }
                        },
                        title = { Text(text = stringResource(Res.string.settings_jellyfin_login)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = stringResource(Res.string.settings_jellyfin_login_dialog_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { usernameInput = it },
                                    label = {
                                        Text(text = stringResource(Res.string.settings_jellyfin_login_username))
                                    },
                                    singleLine = true,
                                    enabled = !isLoggingIn,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = {
                                        Text(text = stringResource(Res.string.settings_jellyfin_login_password))
                                    },
                                    singleLine = true,
                                    enabled = !isLoggingIn,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (!isLoggingIn) {
                                                viewModel.loginJellyfin(usernameInput, passwordInput)
                                            }
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (loginState is JellyfinLoginState.Failure) {
                                    Text(
                                        text = formatJellyfinErrorReason(
                                            (loginState as JellyfinLoginState.Failure).error,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !isLoggingIn,
                                onClick = {
                                    showLoginDialog = false
                                    viewModel.resetJellyfinLoginState()
                                },
                            ) {
                                Text(text = stringResource(Res.string.dialog_cancel))
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = !isLoggingIn,
                                onClick = { viewModel.loginJellyfin(usernameInput, passwordInput) },
                            ) {
                                if (isLoggingIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(text = stringResource(Res.string.settings_jellyfin_login_action))
                                }
                            }
                        },
                    )
                }

                Preference(
                    title = { Text(text = stringResource(Res.string.settings_jellyfin_login)) },
                    summary = {
                        Text(
                            text = if (jellyfinApiKey.isNotBlank() && jellyfinUsername.isNotBlank()) {
                                stringResource(Res.string.settings_jellyfin_login_signed_in, jellyfinUsername)
                            } else {
                                stringResource(Res.string.settings_jellyfin_login_desc)
                            },
                        )
                    },
                    onClick = {
                        viewModel.resetJellyfinLoginState()
                        showLoginDialog = true
                    },
                )
            }

            item {
                val jellyfinApiKey by viewModel.jellyfinApiKey.flow.collectAsStateWithLifecycle()
                val jellyfinUsername by viewModel.jellyfinUsername.flow.collectAsStateWithLifecycle()
                TextFieldPreference(
                    value = jellyfinApiKey,
                    onValueChange = { viewModel.onJellyfinManualTokenChanged(it) },
                    textToValue = { it.trim() },
                    title = { Text(text = stringResource(Res.string.settings_jellyfin_api_key)) },
                    summary = {
                        Text(
                            text = when {
                                jellyfinApiKey.isBlank() ->
                                    stringResource(Res.string.settings_jellyfin_not_configured)
                                jellyfinUsername.isNotBlank() ->
                                    stringResource(Res.string.settings_jellyfin_configured_user, jellyfinUsername)
                                else ->
                                    stringResource(Res.string.settings_jellyfin_configured)
                            },
                        )
                    },
                    textField = { value, onValueChange, onOk ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = onValueChange,
                            placeholder = {
                                Text(text = stringResource(Res.string.settings_jellyfin_api_key_placeholder))
                            },
                            keyboardActions = KeyboardActions { onOk() },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            }

            item {
                val connectionTestState by viewModel.jellyfinConnectionTestState.collectAsStateWithLifecycle()
                val preferenceTheme = LocalPreferenceTheme.current
                val isTesting = connectionTestState is JellyfinConnectionTestState.Testing

                Column(modifier = Modifier.fillMaxWidth()) {
                    Preference(
                        title = { Text(text = stringResource(Res.string.settings_jellyfin_test_connection)) },
                        summary = {
                            val summaryText = when (val state = connectionTestState) {
                                JellyfinConnectionTestState.Idle ->
                                    stringResource(Res.string.settings_jellyfin_test_connection_desc)
                                JellyfinConnectionTestState.Testing ->
                                    stringResource(Res.string.settings_jellyfin_test_testing)
                                is JellyfinConnectionTestState.Success ->
                                    formatJellyfinSuccessText(state)
                                is JellyfinConnectionTestState.Failure ->
                                    stringResource(Res.string.settings_jellyfin_test_failed)
                            }
                            val summaryColor = when (connectionTestState) {
                                is JellyfinConnectionTestState.Success -> LocalCustomColors.current.seederColor
                                is JellyfinConnectionTestState.Failure -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = summaryText,
                                color = summaryColor,
                            )
                        },
                        widgetContainer = {
                            when (connectionTestState) {
                                JellyfinConnectionTestState.Testing -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .padding(end = preferenceTheme.horizontalSpacing)
                                            .size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                }
                                is JellyfinConnectionTestState.Success -> {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = LocalCustomColors.current.seederColor,
                                        modifier = Modifier.padding(end = preferenceTheme.horizontalSpacing),
                                    )
                                }
                                is JellyfinConnectionTestState.Failure -> {
                                    Icon(
                                        imageVector = Icons.Filled.Error,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(end = preferenceTheme.horizontalSpacing),
                                    )
                                }
                                JellyfinConnectionTestState.Idle -> Unit
                            }
                        },
                        enabled = !isTesting,
                        onClick = { viewModel.testJellyfinConnection() },
                    )

                    AnimatedVisibility(
                        visible = connectionTestState is JellyfinConnectionTestState.Success ||
                            connectionTestState is JellyfinConnectionTestState.Failure,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        when (val state = connectionTestState) {
                            is JellyfinConnectionTestState.Success -> {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        LocalCustomColors.current.seederColor.copy(alpha = 0.4f),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = LocalCustomColors.current.seederColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = formatJellyfinSuccessText(state),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            is JellyfinConnectionTestState.Failure -> {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Error,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(18.dp),
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = stringResource(Res.string.settings_jellyfin_test_failed_title),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = formatJellyfinErrorReason(state.error),
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                            }
                            JellyfinConnectionTestState.Idle, JellyfinConnectionTestState.Testing -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatJellyfinSuccessText(state: JellyfinConnectionTestState.Success): String {
    val serverInfo = listOfNotNull(
        state.serverName,
        state.version?.let { "v$it" },
    ).joinToString(" ")
    val userSuffix = state.username?.let {
        stringResource(Res.string.settings_jellyfin_test_success_user, it)
    }
    val combined = listOfNotNull(serverInfo.takeIf { it.isNotEmpty() }, userSuffix).joinToString(" ")
    return if (combined.isNotEmpty()) {
        stringResource(Res.string.settings_jellyfin_test_success_with_info, combined)
    } else {
        stringResource(Res.string.settings_jellyfin_test_success)
    }
}

@Composable
private fun formatJellyfinErrorReason(error: JellyfinConnectionError): String = when (error) {
    JellyfinConnectionError.EmptyServerUrl ->
        stringResource(Res.string.settings_jellyfin_test_error_empty_url)
    JellyfinConnectionError.EmptyApiKey ->
        stringResource(Res.string.settings_jellyfin_test_error_empty_api_key)
    JellyfinConnectionError.EmptyUsername ->
        stringResource(Res.string.settings_jellyfin_test_error_empty_username)
    JellyfinConnectionError.InvalidUrl ->
        stringResource(Res.string.settings_jellyfin_test_error_invalid_url)
    JellyfinConnectionError.InvalidApiKey ->
        stringResource(Res.string.settings_jellyfin_test_error_invalid_api_key)
    JellyfinConnectionError.InvalidCredentials ->
        stringResource(Res.string.settings_jellyfin_test_error_invalid_credentials)
    JellyfinConnectionError.Forbidden ->
        stringResource(Res.string.settings_jellyfin_test_error_forbidden)
    JellyfinConnectionError.EndpointNotFound ->
        stringResource(Res.string.settings_jellyfin_test_error_not_found)
    is JellyfinConnectionError.HttpError ->
        stringResource(Res.string.settings_jellyfin_test_error_http, error.code)
    JellyfinConnectionError.CannotConnect ->
        stringResource(Res.string.settings_jellyfin_test_error_cannot_connect)
    JellyfinConnectionError.UnknownHost ->
        stringResource(Res.string.settings_jellyfin_test_error_unknown_host)
    JellyfinConnectionError.Timeout ->
        stringResource(Res.string.settings_jellyfin_test_error_timeout)
    JellyfinConnectionError.NoInternet ->
        stringResource(Res.string.settings_jellyfin_test_error_no_internet)
    is JellyfinConnectionError.SslError ->
        stringResource(Res.string.settings_jellyfin_test_error_ssl, error.detail.orEmpty())
    is JellyfinConnectionError.UnexpectedResponse ->
        stringResource(Res.string.settings_jellyfin_test_error_unexpected_response)
    is JellyfinConnectionError.Unknown ->
        stringResource(Res.string.settings_jellyfin_test_error_unknown, error.detail)
}

@Composable
expect fun DefaultMagnetHandlerPreference()
