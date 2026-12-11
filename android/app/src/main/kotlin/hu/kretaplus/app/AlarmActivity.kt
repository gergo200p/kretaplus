package hu.kretaplus.app

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.design.GridPaper
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.OutlineButton
import hu.kretaplus.app.design.SlabButton
import hu.kretaplus.kit.KretaDate
import kotlinx.coroutines.delay
import java.time.Instant

/** Full-screen smart alarm, shown over the lock screen. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        val title = intent.getStringExtra(Scheduler.EXTRA_TITLE) ?: "Jó reggelt!"
        val text = intent.getStringExtra(Scheduler.EXTRA_TEXT) ?: ""
        setContent {
            var now by remember { mutableStateOf(Instant.now()) }
            LaunchedEffect(Unit) { while (true) { delay(1000); now = Instant.now() } }
            Box(Modifier.fillMaxSize().background(K.ink)) {
                GridPaper(Modifier.matchParentSize())
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = K.contentX, end = 24.dp, top = 40.dp, bottom = 32.dp)) {
                    MarginNote("OKOS ÉBRESZTŐ", color = K.highlighter, size = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(KretaDate.time(now), style = KFont.condensed(120.sp, K.paper))
                    Text(title, style = KFont.display(34.sp, K.paper))
                    Spacer(Modifier.height(10.dp))
                    Text(text, style = KFont.semi(18.sp, K.paper))
                    Spacer(Modifier.weight(1f))
                    SlabButton("Leállítás") { Scheduler.stopRinging(this@AlarmActivity); finish() }
                    Spacer(Modifier.height(12.dp))
                    OutlineButton("Szundi 5 perc", Modifier.fillMaxWidth()) { Scheduler.snooze(this@AlarmActivity); finish() }
                }
            }
        }
    }
}
