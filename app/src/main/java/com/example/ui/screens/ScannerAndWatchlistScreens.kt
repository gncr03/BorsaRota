package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BistStockCatalog
import com.example.model.BistSector
import com.example.ui.BistUiState
import com.example.ui.SignalFilter
import com.example.ui.components.Bist100HeaderCard
import com.example.ui.components.MarketErrorCard
import com.example.ui.components.StockScanCard
import com.example.ui.theme.LocalMarketColors

@Composable
fun ScannerScreen(
    uiState: BistUiState,
    onSearchChange: (String) -> Unit,
    onSignalFilterChange: (SignalFilter) -> Unit,
    onSectorChange: (BistSector) -> Unit,
    onRefresh: () -> Unit,
    onScanAllBist: () -> Unit,
    onOpenStock: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val normalizedQuery = BistStockCatalog.normalizeSymbol(uiState.searchQuery)
    val scanned = uiState.scannedList

    // Offer instant live lookup if the user typed a valid BIST ticker not currently in results
    val showDirectAnalyzeCta = normalizedQuery.length in 3..6 &&
        scanned.none { it.symbol.equals(normalizedQuery, ignoreCase = true) }

    // Surface matching catalog stocks from the complete 500+ BIST catalog even before full scan completes
    val trimmedQuery = uiState.searchQuery.trim()
    val unloadedCatalogMatches = if (trimmedQuery.isNotEmpty() || uiState.selectedSector != BistSector.ALL) {
        BistStockCatalog.allStocks.filter { info ->
            val matchesQuery = trimmedQuery.isEmpty() ||
                info.symbol.contains(normalizedQuery, ignoreCase = true) ||
                info.name.contains(trimmedQuery, ignoreCase = true)
            val matchesSector = uiState.selectedSector == BistSector.ALL || info.sector == uiState.selectedSector
            matchesQuery && matchesSector && info.symbol !in uiState.analyses
        }.take(25)
    } else {
        emptyList()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "bist100_header") {
            Bist100HeaderCard(
                bist100 = uiState.bist100,
                buyCount = uiState.buyOpportunityCount,
                totalScanned = uiState.analyses.size,
                riskProfile = uiState.settings.riskProfile,
                isRefreshing = uiState.isScanning,
                autoRefreshEnabled = uiState.settings.autoRefreshEnabled,
                secondsUntilNextRefresh = uiState.secondsUntilNextRefresh,
                lastSyncedMillis = uiState.lastSyncedMillis,
                onRefresh = onRefresh
            )
        }

        if (uiState.analyses.size < uiState.catalogTotalCount || uiState.fullScanStatusMessage != null) {
            item(key = "scanner_full_catalog_cta") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(marketColors.bullishContainer.copy(alpha = 0.7f))
                        .border(1.dp, marketColors.bullish.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onScanAllBist)
                        .testTag("scanner_scan_all_bist_button")
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.isFullCatalogScanning) {
                                val progressHint = if (uiState.fullScanTotalCount > 0) {
                                    " • ${uiState.fullScanProcessedCount}/${uiState.fullScanTotalCount}"
                                } else {
                                    ""
                                }
                                "Tüm BIST Taranıyor (${uiState.analyses.size} Hisse$progressHint) • Durdur"
                            } else {
                                "Tüm BIST Hisselerini Tara (${uiState.analyses.size}/${uiState.catalogTotalCount})"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = marketColors.bullish
                        )
                        Text(
                            text = uiState.fullScanStatusMessage
                                ?: "Yıldız, Ana ve Alt Pazar dahil ${uiState.catalogTotalCount} BIST hissesi eklendi — arayarak anında AI + canlı analiz açabilirsiniz",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (uiState.isFullCatalogScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = marketColors.bullish
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = marketColors.bullish
                        )
                    }
                }
            }
        }

        item(key = "search_input") {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stock_search_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChange("") },
                            modifier = Modifier.testTag("clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Aramayı temizle"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (normalizedQuery.length in 2..8) {
                            onOpenStock(normalizedQuery)
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = marketColors.bullish,
                    unfocusedBorderColor = marketColors.cardBorder
                )
            )
        }

        if (showDirectAnalyzeCta) {
            item(key = "direct_analyze_cta") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(marketColors.bullishContainer)
                        .border(1.dp, marketColors.bullish.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable { onOpenStock(normalizedQuery) }
                        .testTag("analyze_custom_symbol_button")
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QueryStats,
                            contentDescription = null,
                            tint = marketColors.bullish
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.search_analyze_custom, normalizedQuery),
                            style = MaterialTheme.typography.titleSmall,
                            color = marketColors.bullish
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = marketColors.bullish
                    )
                }
            }
        }

        if (unloadedCatalogMatches.isNotEmpty()) {
            items(unloadedCatalogMatches, key = { "catalog_${it.symbol}" }) { info ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, marketColors.cardBorder, RoundedCornerShape(14.dp))
                        .clickable { onOpenStock(info.symbol) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = info.symbol,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${info.name} • ${info.sector.label} • ${info.bistTier}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Analiz Et",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = marketColors.bullish
                    )
                }
            }
        }

        item(key = "signal_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SignalFilter.entries.forEach { filter ->
                        val chipText = when (filter) {
                            SignalFilter.HIGH_OPPORTUNITY,
                            SignalFilter.BUY_OPPORTUNITY -> "${filter.label} (${uiState.highOpportunityList.size})"
                            else -> filter.label
                        }
                        FilterChip(
                            selected = uiState.selectedSignalFilter == filter,
                            onClick = { onSignalFilterChange(filter) },
                            label = { Text(chipText, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("filter_signal_${filter.name}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = marketColors.bullishContainer,
                                selectedLabelColor = marketColors.bullish
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BistSector.entries.forEach { sector ->
                        FilterChip(
                            selected = uiState.selectedSector == sector,
                            onClick = { onSectorChange(sector) },
                            label = { Text(sector.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("filter_sector_${sector.name}")
                        )
                    }
                }
            }
        }

        if (uiState.scanError != null && uiState.analyses.isEmpty()) {
            item(key = "scan_error") {
                MarketErrorCard(
                    message = uiState.scanError,
                    onRetry = onRefresh
                )
            }
        } else if (uiState.isScanning && uiState.analyses.isEmpty()) {
            item(key = "loading_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = marketColors.bullish)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "BIST hisseleri canlı taranıyor...",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "RSI, MACD, EMA ve destek-direnç seviyeleri hesaplanıyor",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (scanned.isEmpty() && !showDirectAnalyzeCta && unloadedCatalogMatches.isEmpty()) {
            item(key = "empty_filter") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Bu filtreye uygun hisse bulunamadı",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Filtreyi 'Tümü' yapabilir veya arama kutusuna herhangi bir BIST hisse kodunu yazarak canlı analiz edebilirsiniz.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(scanned, key = { it.symbol }) { analysis ->
                StockScanCard(
                    analysis = analysis,
                    isFavorite = analysis.symbol in uiState.settings.favoriteSymbols,
                    onClick = { onOpenStock(analysis.symbol) },
                    onToggleFavorite = { onToggleFavorite(analysis.symbol) },
                    finalDecision = uiState.finalDecisionFor(analysis)
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun WatchlistScreen(
    uiState: BistUiState,
    onOpenStock: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val itemsList = uiState.watchlistAnalyses
    val inBuyZoneCount = itemsList.count { it.tradePlan.isCurrentlyInBuyZone }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "watchlist_summary") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Takip Listem",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${uiState.settings.favoriteSymbols.size} hisse takip ediliyor • $inBuyZoneCount hisse alım bölgesinde",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (inBuyZoneCount > 0) marketColors.bullish else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (uiState.settings.favoriteSymbols.isEmpty()) {
            item(key = "empty_watchlist") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(marketColors.neutralContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = marketColors.neutral,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.empty_watchlist_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.empty_watchlist_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (itemsList.isEmpty() && uiState.isScanning) {
            item(key = "watchlist_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = marketColors.bullish)
                }
            }
        } else if (itemsList.isEmpty() && uiState.scanError != null) {
            item(key = "watchlist_error") {
                MarketErrorCard(message = uiState.scanError, onRetry = onRefresh)
            }
        } else {
            items(itemsList, key = { it.symbol }) { analysis ->
                StockScanCard(
                    analysis = analysis,
                    isFavorite = true,
                    onClick = { onOpenStock(analysis.symbol) },
                    onToggleFavorite = { onToggleFavorite(analysis.symbol) },
                    finalDecision = uiState.finalDecisionFor(analysis)
                )
            }
        }

        item(key = "watchlist_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
