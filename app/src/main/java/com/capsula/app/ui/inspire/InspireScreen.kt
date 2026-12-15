package com.capsula.app.ui.inspire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.capsula.app.data.model.Quote
import com.capsula.app.domain.TimeFormatter
import com.capsula.app.ui.AppViewModelProvider
import com.capsula.app.ui.components.CapsulaBottomBar
import com.capsula.app.ui.components.EmptyState
import com.capsula.app.ui.navigation.TopLevelDestination
import com.capsula.app.ui.theme.CapsulaTheme

// Экран Inspire: цитаты из REST API, чтобы было с чего начать письмо себе в будущее.
// Цитаты хранятся в Room, поэтому без интернета экран показывает последнюю загруженную порцию.
// UI ничего не знает про Retrofit и Room: он только показывает состояние из InspireViewModel.
@Composable
fun InspireScreen(
    onWriteLetter: () -> Unit,
    onNavigateToTab: (TopLevelDestination) -> Unit,
    viewModel: InspireViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Автоматическое обновление при каждом открытии экрана (если кэш старше 30 минут).
    LaunchedEffect(Unit) { viewModel.onScreenVisible() }

    InspireContent(
        uiState = uiState,
        onRefresh = viewModel::onRefreshClick,
        onWriteLetter = onWriteLetter,
        onNavigateToTab = onNavigateToTab,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspireContent(
    uiState: InspireUiState,
    onRefresh: () -> Unit,
    onWriteLetter: () -> Unit,
    onNavigateToTab: (TopLevelDestination) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Inspire") },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !uiState.isRefreshing) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Load other quotes")
                    }
                },
            )
        },
        bottomBar = { CapsulaBottomBar(selected = TopLevelDestination.INSPIRE, onSelect = onNavigateToTab) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                // Кэш пуст: показываем загрузку или ошибку на весь экран.
                uiState.quotes.isEmpty() && (uiState.isLoading || uiState.isRefreshing) ->
                    LoadingState(Modifier.align(Alignment.Center))

                uiState.quotes.isEmpty() && uiState.errorMessage != null -> EmptyState(
                    emoji = "📡",
                    title = "Couldn't load quotes",
                    body = uiState.errorMessage,
                    modifier = Modifier.align(Alignment.Center),
                    actionLabel = "Retry",
                    onAction = onRefresh,
                )

                uiState.quotes.isEmpty() -> EmptyState(
                    emoji = "💭",
                    title = "No quotes yet",
                    body = "Tap refresh to load some words to start your letter with.",
                    modifier = Modifier.align(Alignment.Center),
                    actionLabel = "Load quotes",
                    onAction = onRefresh,
                )

                // Есть кэш: показываем его, а состояние обновления — сверху.
                else -> Column(Modifier.fillMaxSize()) {
                    if (uiState.isRefreshing) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    if (uiState.errorMessage != null) {
                        OfflineBanner(
                            message = uiState.errorMessage,
                            lastUpdated = uiState.lastUpdated,
                            onRetry = onRefresh,
                        )
                    }
                    QuoteList(
                        quotes = uiState.quotes,
                        lastUpdated = uiState.lastUpdated,
                        onWriteLetter = onWriteLetter,
                    )
                }
            }
        }
    }
}

// Сеть недоступна, но цитаты есть в кэше: говорим об этом и даём повторить.
@Composable
private fun OfflineBanner(message: String, lastUpdated: Long?, onRetry: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (lastUpdated != null) {
                    Text(
                        text = "Showing quotes saved on ${TimeFormatter.dateTime(lastUpdated)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator()
        Text(
            text = "Looking for good words…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// LazyColumn рисует только видимые карточки, поэтому список из сети не тормозит.
@Composable
private fun QuoteList(quotes: List<Quote>, lastUpdated: Long?, onWriteLetter: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Read a few lines, pick the one that feels right, and write to your future self.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (lastUpdated != null) {
                Text(
                    text = "Updated ${TimeFormatter.dateTime(lastUpdated)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(quotes, key = { it.id }) { quote ->
            QuoteCard(quote)
        }
        item {
            Button(onClick = onWriteLetter, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Write a letter")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuoteCard(quote: Quote) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "“${quote.text}”",
                style = MaterialTheme.typography.bodyLarge,
                fontStyle = FontStyle.Italic,
            )
            Text(
                text = quote.author,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun InspirePreview() {
    CapsulaTheme {
        InspireContent(
            uiState = InspireUiState(
                quotes = listOf(
                    Quote(1, "The best way to predict the future is to create it.", "Peter Drucker"),
                    Quote(2, "Little by little, one travels far.", "J.R.R. Tolkien"),
                ),
                isLoading = false,
                errorMessage = "No internet connection. Check your network and try again.",
                lastUpdated = 1_700_000_000_000L,
            ),
            onRefresh = {},
            onWriteLetter = {},
            onNavigateToTab = {},
        )
    }
}

@Preview(showSystemUi = true)
@Composable
private fun InspireErrorPreview() {
    CapsulaTheme {
        InspireContent(
            uiState = InspireUiState(
                isLoading = false,
                errorMessage = "No internet connection. Check your network and try again.",
            ),
            onRefresh = {},
            onWriteLetter = {},
            onNavigateToTab = {},
        )
    }
}
