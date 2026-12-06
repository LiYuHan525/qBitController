package dev.bartuzen.qbitcontroller.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bartuzen.qbitcontroller.model.JellyfinLibrarySearchState
import dev.bartuzen.qbitcontroller.model.JellyfinMediaItem
import dev.bartuzen.qbitcontroller.model.JellyfinSearchMode
import dev.bartuzen.qbitcontroller.ui.components.ActionMenuItem
import dev.bartuzen.qbitcontroller.ui.components.AppBarActions
import dev.bartuzen.qbitcontroller.ui.components.JellyfinCodeTagPills
import dev.bartuzen.qbitcontroller.ui.components.PullToRefreshBox
import dev.bartuzen.qbitcontroller.ui.components.SwipeableSnackbarHost
import dev.bartuzen.qbitcontroller.utils.getString
import dev.bartuzen.qbitcontroller.utils.stringResource
import dev.bartuzen.qbitcontroller.utils.toClipEntry
import dev.bartuzen.qbitcontroller.utils.topAppBarColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel
import qbitcontroller.composeapp.generated.resources.Res
import qbitcontroller.composeapp.generated.resources.dialog_cancel
import qbitcontroller.composeapp.generated.resources.dialog_ok
import qbitcontroller.composeapp.generated.resources.jellyfin_search_actors
import qbitcontroller.composeapp.generated.resources.jellyfin_search_copied
import qbitcontroller.composeapp.generated.resources.jellyfin_search_empty
import qbitcontroller.composeapp.generated.resources.jellyfin_search_empty_date
import qbitcontroller.composeapp.generated.resources.jellyfin_search_empty_query_date
import qbitcontroller.composeapp.generated.resources.jellyfin_search_error
import qbitcontroller.composeapp.generated.resources.jellyfin_search_hint_actor
import qbitcontroller.composeapp.generated.resources.jellyfin_search_hint_code
import qbitcontroller.composeapp.generated.resources.jellyfin_search_idle_desc
import qbitcontroller.composeapp.generated.resources.jellyfin_search_mode_actor
import qbitcontroller.composeapp.generated.resources.jellyfin_search_mode_code
import qbitcontroller.composeapp.generated.resources.jellyfin_search_not_configured
import qbitcontroller.composeapp.generated.resources.jellyfin_search_original_name
import qbitcontroller.composeapp.generated.resources.jellyfin_search_result_count
import qbitcontroller.composeapp.generated.resources.jellyfin_search_result_count_code
import qbitcontroller.composeapp.generated.resources.jellyfin_search_start_date
import qbitcontroller.composeapp.generated.resources.jellyfin_search_start_date_clear
import qbitcontroller.composeapp.generated.resources.jellyfin_search_start_date_from
import qbitcontroller.composeapp.generated.resources.jellyfin_search_title
import qbitcontroller.composeapp.generated.resources.search_start_action_start
import qbitcontroller.composeapp.generated.resources.torrent_add_jellyfin_retry
import kotlin.time.Instant

@Composable
fun JellyfinSearchScreen(
    navigateToStartFlow: Flow<Unit>,
    modifier: Modifier = Modifier,
    viewModel: JellyfinSearchViewModel = koinViewModel(),
) {
    val isConfigured by viewModel.isJellyfinConfigured.collectAsStateWithLifecycle()
    val searchMode by viewModel.searchMode.collectAsStateWithLifecycle()
    val minPremiereDate by viewModel.minPremiereDate.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    var queryText by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    var showStartDatePicker by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(navigateToStartFlow) {
        navigateToStartFlow.collectLatest {
            listState.animateScrollToItem(0)
        }
    }

    fun triggerSearch() {
        keyboardController?.hide()
        viewModel.search(queryText.text)
    }

    val isSearching = searchState is JellyfinLibrarySearchState.Searching

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = minPremiereDate?.let(::isoDateToEpochMillis),
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedDate = datePickerState.selectedDateMillis?.let(::epochMillisToIsoDate)
                        showStartDatePicker = false
                        if (pickedDate != null) {
                            keyboardController?.hide()
                            viewModel.setMinPremiereDate(pickedDate, queryText.text)
                        }
                    },
                    enabled = datePickerState.selectedDateMillis != null,
                ) {
                    Text(text = stringResource(Res.string.dialog_ok))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (minPremiereDate != null) {
                        TextButton(
                            onClick = {
                                showStartDatePicker = false
                                viewModel.setMinPremiereDate(null, queryText.text)
                            },
                        ) {
                            Text(text = stringResource(Res.string.jellyfin_search_start_date_clear))
                        }
                    }
                    TextButton(onClick = { showStartDatePicker = false }) {
                        Text(text = stringResource(Res.string.dialog_cancel))
                    }
                }
            },
        ) {
            DatePicker(
                state = datePickerState,
                showModeToggle = true,
            )
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
        ),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.jellyfin_search_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    val actionMenuItems = listOf(
                        ActionMenuItem(
                            title = stringResource(Res.string.search_start_action_start),
                            icon = Icons.Filled.Search,
                            onClick = { triggerSearch() },
                            showAsAction = true,
                        ),
                    )
                    AppBarActions(items = actionMenuItems)
                },
                colors = listState.topAppBarColors(),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            )
        },
        snackbarHost = {
            SwipeableSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh(queryText.text) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "search_bar") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = queryText,
                            onValueChange = { newValue ->
                                val wasNotBlank = queryText.text.isNotBlank()
                                queryText = newValue
                                if (wasNotBlank && newValue.text.isBlank()) {
                                    viewModel.clearQuery()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text(
                                    text = stringResource(
                                        if (searchMode == JellyfinSearchMode.ACTOR) {
                                            Res.string.jellyfin_search_hint_actor
                                        } else {
                                            Res.string.jellyfin_search_hint_code
                                        },
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (searchMode == JellyfinSearchMode.ACTOR) {
                                        Icons.Filled.Person
                                    } else {
                                        Icons.Filled.Search
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingIcon = if (queryText.text.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = {
                                            queryText = TextFieldValue()
                                            viewModel.clearQuery()
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Clear,
                                            contentDescription = null,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = searchMode == JellyfinSearchMode.CODE_OR_TITLE,
                                onClick = {
                                    viewModel.setSearchMode(JellyfinSearchMode.CODE_OR_TITLE, queryText.text)
                                },
                                label = { Text(text = stringResource(Res.string.jellyfin_search_mode_code)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Tag,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                            FilterChip(
                                selected = searchMode == JellyfinSearchMode.ACTOR,
                                onClick = {
                                    viewModel.setSearchMode(JellyfinSearchMode.ACTOR, queryText.text)
                                },
                                label = { Text(text = stringResource(Res.string.jellyfin_search_mode_actor)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                            FilterChip(
                                selected = minPremiereDate != null,
                                onClick = { showStartDatePicker = true },
                                label = {
                                    Text(
                                        text = minPremiereDate?.let {
                                            stringResource(Res.string.jellyfin_search_start_date_from, it)
                                        } ?: stringResource(Res.string.jellyfin_search_start_date),
                                        maxLines = 1,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.DateRange,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                trailingIcon = if (minPremiereDate != null) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(Res.string.jellyfin_search_start_date_clear),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    viewModel.setMinPremiereDate(null, queryText.text)
                                                },
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }

                if (!isConfigured) {
                    item(key = "not_configured") {
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(Res.string.jellyfin_search_not_configured),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    when (val state = searchState) {
                        JellyfinLibrarySearchState.Idle -> {
                            item(key = "idle") {
                                Text(
                                    text = stringResource(Res.string.jellyfin_search_idle_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                        JellyfinLibrarySearchState.NotConfigured -> {
                            item(key = "not_configured_state") {
                                Text(
                                    text = stringResource(Res.string.jellyfin_search_not_configured),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        is JellyfinLibrarySearchState.Searching -> Unit
                        is JellyfinLibrarySearchState.Error -> {
                            item(key = "error") {
                                OutlinedCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(Res.string.jellyfin_search_error),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                            state.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                                                Text(
                                                    text = reason,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        IconButton(onClick = { viewModel.search(state.query) }) {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = stringResource(Res.string.torrent_add_jellyfin_retry),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        is JellyfinLibrarySearchState.Results -> {
                            if (state.items.isEmpty()) {
                                item(key = "empty") {
                                    OutlinedCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.SearchOff,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            val emptyText = when {
                                                state.query.isNotBlank() && state.minPremiereDate != null -> {
                                                    stringResource(
                                                        Res.string.jellyfin_search_empty_query_date,
                                                        state.query,
                                                        state.minPremiereDate,
                                                    )
                                                }
                                                state.minPremiereDate != null -> {
                                                    stringResource(
                                                        Res.string.jellyfin_search_empty_date,
                                                        state.minPremiereDate,
                                                    )
                                                }
                                                else -> {
                                                    stringResource(Res.string.jellyfin_search_empty, state.query)
                                                }
                                            }
                                            Text(
                                                text = emptyText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            } else {
                                item(key = "result_header") {
                                    val baseHeader = if (state.normalizedCode != null) {
                                        stringResource(
                                            Res.string.jellyfin_search_result_count_code,
                                            state.items.size,
                                            state.normalizedCode,
                                        )
                                    } else {
                                        stringResource(
                                            Res.string.jellyfin_search_result_count,
                                            state.items.size,
                                        )
                                    }
                                    val headerText = state.minPremiereDate?.let { startDate ->
                                        val dateLabel = stringResource(
                                            Res.string.jellyfin_search_start_date_from,
                                            startDate,
                                        )
                                        "$baseHeader · $dateLabel"
                                    } ?: baseHeader
                                    Text(
                                        text = headerText,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                items(
                                    items = state.items,
                                    key = { item -> item.id.ifBlank { item.displayPath ?: item.name } },
                                ) { item ->
                                    JellyfinSearchResultCard(
                                        item = item,
                                        onClick = {
                                            val textToCopy = item.extractedCode ?: item.existingOriginalName
                                            scope.launch {
                                                clipboard.setClipEntry(textToCopy.toClipEntry())
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(
                                                    getString(Res.string.jellyfin_search_copied, textToCopy),
                                                )
                                            }
                                        },
                                        onActorClick = { actorName ->
                                            keyboardController?.hide()
                                            queryText = TextFieldValue(
                                                text = actorName,
                                                selection = TextRange(actorName.length),
                                            )
                                            viewModel.searchActor(actorName)
                                            scope.launch {
                                                listState.animateScrollToItem(0)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
                }
            }

            AnimatedVisibility(
                visible = isSearching,
                enter = expandVertically(tween(durationMillis = 300)),
                exit = shrinkVertically(tween(durationMillis = 300)),
            ) {
                LinearProgressIndicator(
                    strokeCap = StrokeCap.Butt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
            }
        }
    }
}

@Composable
private fun JellyfinSearchResultCard(
    item: JellyfinMediaItem,
    onClick: () -> Unit,
    onActorClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val code = item.extractedCode
            val primaryHeading = code ?: item.existingOriginalName
            val tags = item.extractedCodeTags
            val scrapedTitle = item.displayTitle.trim().takeIf { title ->
                title.isNotEmpty() &&
                    !title.equals(primaryHeading, ignoreCase = true) &&
                    !title.equals(item.existingFileStem, ignoreCase = true)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = primaryHeading,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    JellyfinCodeTagPills(tags = tags)
                }

                item.releaseDateText?.let { releaseDate ->
                    Text(
                        text = releaseDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (scrapedTitle != null) {
                Text(
                    text = scrapedTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.actors.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.jellyfin_search_actors, "").trimEnd(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    item.actors.forEach { actor ->
                        Text(
                            text = actor,
                            style = MaterialTheme.typography.bodySmall.copy(
                                textDecoration = TextDecoration.Underline,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onActorClick(actor) }
                                .padding(horizontal = 2.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            val existingName = item.existingOriginalName
            if (!existingName.equals(primaryHeading, ignoreCase = true) &&
                !existingName.equals(scrapedTitle, ignoreCase = true)
            ) {
                Text(
                    text = stringResource(Res.string.jellyfin_search_original_name, existingName),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun epochMillisToIsoDate(epochMillis: Long): String =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.UTC).date.toString()

private fun isoDateToEpochMillis(isoDate: String): Long? = runCatching {
    LocalDate.parse(isoDate).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
}.getOrNull()
