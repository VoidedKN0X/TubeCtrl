package com.vknxworks.tubectrl.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

/** Pull a list down to ask it again, as in the other Ctrl apps. Null [onRefresh]: the list isn't from the network. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullDown(refreshing: Boolean, onRefresh: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (onRefresh == null) {
        Box(modifier.fillMaxSize(), content = content)
        return
    }
    // Shown for a moment at least: an answer (or "no connection") within one frame would leave the indicator hanging.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(pulled) {
        if (!pulled) return@LaunchedEffect
        delay(400)
        pulled = false
    }
    PullToRefreshBox(isRefreshing = refreshing || pulled, onRefresh = { pulled = true; onRefresh() }, modifier = modifier.fillMaxSize(), content = content)
}

/** A paged list that can be pulled down; loading, "couldn't load" and "nothing here" can be pulled too. */
@Composable
fun PullDown(state: PagedState, status: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    PullDown(state.refreshing, state::pull, modifier) {
        if (state.items.isEmpty()) LazyColumn(Modifier.fillMaxSize()) { item { status() } } else content()
    }
}
