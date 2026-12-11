package hu.kretaplus.app.ui

import androidx.activity.compose.BackHandler
import hu.kretaplus.app.design.hardShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.AppTab
import hu.kretaplus.app.Route
import hu.kretaplus.app.design.AccentChoice
import hu.kretaplus.app.design.Glyph
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.LocalAccent
import hu.kretaplus.app.design.LocalStaticMotion
import hu.kretaplus.app.design.PenGlyph
import hu.kretaplus.app.wrapped.WrappedStory

@Composable
fun KretaPlusRoot(model: AppModel, staticMotion: Boolean) {
    val accent = AccentChoice.entries.firstOrNull { it.name == model.settings.accent }?.color ?: K.redPen
    CompositionLocalProvider(LocalAccent provides accent, LocalStaticMotion provides (staticMotion || model.isUiTest)) {
        Box(Modifier.fillMaxSize().background(K.ink)) {
            when (model.phase) {
                AppModel.Phase.Loading -> {}
                AppModel.Phase.Login -> LoginScreen(model, model.loginPrefill, isReauth = false)
                AppModel.Phase.Ready -> MainTabs(model)
            }
            if (model.showLoginSheet && model.phase == AppModel.Phase.Ready) {
                LoginScreen(model, model.loginPrefill, isReauth = model.loginPrefill != null, onClose = { model.showLoginSheet = false })
            }
            model.wrappedReport?.let { r ->
                WrappedStory(r, model.wrappedStartIndex, autoplay = !model.isUiTest, onClose = { model.wrappedReport = null })
            }
            if (model.locked) hu.kretaplus.app.LockScreen(model)
        }
    }
}

@Composable
private fun MainTabs(model: AppModel) {
    BackHandler(enabled = model.stack.isNotEmpty()) { model.pop() }
    BackHandler(enabled = model.stack.isEmpty() && model.tab != AppTab.Today) { model.select(AppTab.Today) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Tablets and unfolded foldables: a side rail like the iPad sidebar, pages kept to a readable width.
        val wide = maxWidth >= 600.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) SideRail(model)
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.fillMaxHeight().widthIn(max = 760.dp)) { TabContent(model) }
            }
        }
        // Paper never scrolls under the clock: a solid ink band behind the status bar.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(K.ink.copy(alpha = 0.94f)))
        if (!wide) TabBar(model, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TabContent(model: AppModel) {
    when (val top = model.stack.lastOrNull()) {
        is Route.SubjectDetail -> SubjectDetailScreen(model, top.key)
        is Route.TestDetail -> TestDetailScreen(model, top.id)
        is Route.MessageDetail -> MessageDetailScreen(model, top.id)
        Route.Debug -> DebugScreen(model, onBack = { model.pop() })
        null -> when (model.tab) {
            AppTab.Today -> TodayScreen(model)
            AppTab.Grades -> GradesScreen(model)
            AppTab.Tests -> TestsScreen(model)
            AppTab.Inbox -> InboxScreen(model, InboxSection.entries.firstOrNull { it.name == model.inboxSection } ?: InboxSection.Homework)
            AppTab.More -> MoreScreen(model)
        }
    }
}

private fun glyphFor(t: AppTab) = when (t) {
    AppTab.Today -> Glyph.Sun; AppTab.Grades -> Glyph.Pencil; AppTab.Tests -> Glyph.Scope
    AppTab.Inbox -> Glyph.Tray; AppTab.More -> Glyph.Dots
}

/** Side rail for wide screens: the "Kréta+" mark and the five tabs, a red margin line on its edge. */
@Composable
private fun SideRail(model: AppModel) {
    val accent = LocalAccent.current
    Column(
        Modifier.fillMaxHeight().width(200.dp).background(K.inkRaised)
            .drawBehind { drawLine(K.redPen.copy(alpha = 0.6f), Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }
            .statusBarsPadding().navigationBarsPadding().padding(top = 24.dp, start = 20.dp, end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Kréta+", style = KFont.condensed(30.sp, K.paper))
        Spacer(Modifier.height(18.dp))
        for (t in AppTab.entries) {
            val on = model.tab == t
            val color = if (on) accent else K.paper.copy(alpha = 0.7f)
            Row(
                Modifier.fillMaxWidth().semantics { selected = on }.clickable(role = Role.Tab, onClickLabel = t.label) { model.select(t) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PenGlyph(glyphFor(t), color, Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(t.label, style = KFont.semi(16.sp, color))
            }
        }
    }
}

/**
 * Floating capsule tab bar (the iOS 26 tab bar's shape, without its glass): solid ink, a hairline
 * edge, the selected tab on a lighter pill with its glyph in the accent colour.
 */
@Composable
private fun TabBar(model: AppModel, modifier: Modifier) {
    val accent = LocalAccent.current
    val capsule = RoundedCornerShape(percent = 50)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 8.dp).fillMaxWidth().height(64.dp)
            .hardShadow(capsule, dy = 4.dp, alpha = 0.45f).clip(capsule).background(K.inkRaised)
            .border(1.dp, K.paper.copy(alpha = 0.10f), capsule).padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in AppTab.entries) {
            val on = model.tab == t
            val color = if (on) accent else K.paper.copy(alpha = 0.85f)
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(capsule).background(if (on) K.paper.copy(alpha = 0.10f) else Color.Transparent)
                    .semantics { selected = on }.clickable(role = Role.Tab, onClickLabel = t.label) { model.select(t) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                PenGlyph(glyphFor(t), color, Modifier.size(24.dp))
                Spacer(Modifier.height(2.dp))
                Text(t.label, style = KFont.note(10.sp, if (on) accent else K.paper.copy(alpha = 0.85f)), maxLines = 1)
            }
        }
    }
}
