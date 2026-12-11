package hu.kretaplus.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import hu.kretaplus.app.ui.KretaPlusRoot

/**
 * Single activity. Debug/screenshot extras mirror the iOS UI-test launch arguments:
 * `--ez demo true --es demoNow 2026-12-09T10:12 --es startTab grades --ez uitest true
 *  --es route subject:matematika --es wrapped year --ei wrappedSlide 3 --ez loginScreen true`.
 */
class MainActivity : FragmentActivity() {
    private val model get() = KretaPlusApp.model(this)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            // Transparent bars: screens paint behind them (the Wrapped slides go edge to edge).
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (model.phase == AppModel.Phase.Loading) model.bootstrap()
        if (savedInstanceState == null) applyExtras(intent)
        if (savedInstanceState == null) model.lockOnStart(coldStart = true)
        val animationsOff = runCatching {
            SystemSettings.Global.getFloat(contentResolver, SystemSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        setContent { KretaPlusRoot(model, staticMotion = animationsOff) }
        if (Build.VERSION.SDK_INT >= 33 && !model.isUiTest) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyExtras(intent)
    }

    private fun applyExtras(i: Intent?) {
        val e = i?.extras ?: return
        if (e.isEmpty) return
        model.applyLaunchOptions(
            demo = e.getBoolean("demo", false),
            demoNow = e.getString("demoNow"),
            startTab = e.getString("startTab"),
            uiTest = e.getBoolean("uitest", false),
            loginScreen = e.getBoolean("loginScreen", false),
            wrapped = e.getString("wrapped"),
            wrappedSlide = e.getInt("wrappedSlide", 0),
            route = e.getString("route"),
            inbox = e.getString("inboxSection"),
        )
        // Screenshot previews of the alarm and lock screens (only together with the uitest flag).
        if (e.getBoolean("uitest", false) && e.getBoolean("alarmPreview", false)) {
            startActivity(Intent(this, AlarmActivity::class.java)
                .putExtra(Scheduler.EXTRA_TITLE, "Jó reggelt!")
                .putExtra(Scheduler.EXTRA_TEXT, model.snapshot?.let { s -> Scheduler.nextWake(s, model.now, 75)?.second }
                    ?.let { "Első óra ${hu.kretaplus.kit.KretaDate.time(it.start)}: ${it.displayName} · ${it.room}" } ?: ""))
        }
        if (e.getBoolean("uitest", false) && e.getBoolean("lockPreview", false)) model.locked = true
        if (e.getBoolean("uitest", false)) FunctionalQa.run(this, model, e)
        // Visual QA: ask the launcher to pin a widget (the screenshot script confirms the dialog).
        e.getString("pinWidget")?.takeIf { e.getBoolean("uitest", false) }?.let { w ->
            val receiver = when (w) {
                "nexttest" -> hu.kretaplus.app.widget.NextTestWidgetReceiver::class.java
                "homework" -> hu.kretaplus.app.widget.HomeworkWidgetReceiver::class.java
                else -> hu.kretaplus.app.widget.TodayWidgetReceiver::class.java
            }
            val awm = android.appwidget.AppWidgetManager.getInstance(this)
            if (awm.isRequestPinAppWidgetSupported) awm.requestPinAppWidget(android.content.ComponentName(this, receiver), null, null)
        }
    }

    override fun onStart() {
        super.onStart()
        model.lockOnStart(coldStart = false)
    }

    override fun onResume() {
        super.onResume()
        model.didBecomeActive()
    }

    override fun onStop() {
        super.onStop()
        model.didEnterBackground()
    }
}
