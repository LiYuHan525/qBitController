package dev.bartuzen.qbitcontroller.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.Flow

@Composable
fun SearchNavHost(
    navigateToStartFlow: Flow<Unit>,
    modifier: Modifier = Modifier,
) {
    JellyfinSearchScreen(
        navigateToStartFlow = navigateToStartFlow,
        modifier = modifier,
    )
}
