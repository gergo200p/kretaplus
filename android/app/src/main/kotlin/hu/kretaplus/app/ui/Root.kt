package hu.kretaplus.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
        }
    }
}

@Composable
private fun MainTabs(model: AppModel) {
    BackHandler(enabled = model.stack.isNotEmpty()) { model.pop() }
    BackHandler(enabled = model.stack.isEmpty() && model.tab != AppTab.Today) { model.select(AppTab.Today) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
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
        // Paper never scrolls under the clock: a solid ink band behind the status bar.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(K.ink.copy(alpha = 0.94f)))
        TabBar(model, Modifier.align(Alignment.BottomCenter))
    }
}

/** Bottom bar: ink strip, pen-drawn glyphs, the selected tab underlined in the accent colour. */
@Composable
private fun TabBar(model: AppModel, modifier: Modifier) {
    val accent = LocalAccent.current
    Row(
        modifier.fillMaxWidth().background(K.inkRaised)
            .drawBehind { drawLine(K.pencil.copy(alpha = 0.3f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .navigationBarsPadding().height(64.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in AppTab.entries) {
            val on = model.tab == t
            val color = if (on) accent else K.paper.copy(alpha = 0.6f)
            val glyph = when (t) {
                AppTab.Today -> Glyph.Sun; AppTab.Grades -> Glyph.Pencil; AppTab.Tests -> Glyph.Scope
                AppTab.Inbox -> Glyph.Tray; AppTab.More -> Glyph.Dots
            }
            Column(
                Modifier.weight(1f).semantics { selected = on }.clickable(role = Role.Tab, onClickLabel = t.label) { model.select(t) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                PenGlyph(glyph, color, Modifier.size(24.dp))
                Text(t.label, style = KFont.note(11.sp, color), maxLines = 1,
                    modifier = Modifier.drawBehind {
                        if (on) drawRect(accent.copy(alpha = 0.9f), topLeft = Offset(0f, size.height - 2.dp.toPx()), size = Size(size.width, 2.dp.toPx()))
                    })
            }
        }
    }
}
