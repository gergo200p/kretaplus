package hu.kretaplus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.design.Glyph
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.NotebookPage
import hu.kretaplus.app.design.PageKind
import hu.kretaplus.app.design.PenGlyph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/** A tab page: paper ruling, pull-to-refresh, scrolling content clear of the status and tab bars. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshablePage(model: AppModel, kind: PageKind = PageKind.Grid, content: @Composable ColumnScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    NotebookPage(kind) {
        PullToRefreshBox(isRefreshing = model.syncing, onRefresh = { scope.launch { model.sync("lehúzás") } }, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 110.dp)) {
                content()
            }
        }
    }
}

/** A pushed page with a back button in the margin. */
@Composable
fun DetailPage(onBack: () -> Unit, kind: PageKind = PageKind.Grid, content: @Composable ColumnScope.() -> Unit) {
    NotebookPage(kind) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 110.dp)) {
            BackRow(onBack)
            content()
        }
    }
}

@Composable
fun BackRow(onBack: () -> Unit, label: String = "Vissza") {
    // Round ink button, like the iOS navigation back button.
    Box(
        Modifier.padding(start = 16.dp, top = 8.dp).size(44.dp).clip(CircleShape).background(K.inkRaised)
            .border(1.dp, K.paper.copy(alpha = 0.10f), CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        PenGlyph(Glyph.Back, K.paper, Modifier.size(22.dp))
    }
}

/** "now", ticking every second unless the clock is pinned (screenshots). */
@Composable
fun rememberNow(model: AppModel, periodMs: Long = 1000): Instant {
    var t by remember { mutableStateOf(model.now) }
    LaunchedEffect(model.fixedNow) {
        if (model.fixedNow != null) { t = model.now; return@LaunchedEffect }
        while (true) { t = model.now; delay(periodMs) }
    }
    return t
}

@Composable
fun BottomSpace() = Spacer(Modifier.fillMaxWidth().height(40.dp))

@Composable
fun Centered(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
