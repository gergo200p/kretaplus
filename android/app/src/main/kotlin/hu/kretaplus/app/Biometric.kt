package hu.kretaplus.app

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import hu.kretaplus.app.design.GridPaper
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.SlabButton

/** Optional lock (fingerprint/face, with the phone's PIN as fallback), like the iOS Face ID lock. */
object Biometric {
    /** A lock only makes sense when the phone itself has a screen lock. */
    fun available(ctx: Context): Boolean = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun prompt(activity: FragmentActivity, title: String, onResult: (Boolean) -> Unit) {
        if (!available(activity)) { onResult(true); return }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
        })
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Kréta+").apply {
            if (Build.VERSION.SDK_INT >= 30) {
                setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            } else {
                @Suppress("DEPRECATION")
                setDeviceCredentialAllowed(true)
            }
        }.build()
        runCatching { prompt.authenticate(info) }.onFailure { onResult(false) }
    }
}

@Composable
fun LockScreen(model: AppModel) {
    val activity = LocalContext.current as? FragmentActivity
    fun unlock() {
        if (activity == null) { model.locked = false; return }
        Biometric.prompt(activity, "Kréta+ feloldása") { ok -> if (ok) model.locked = false }
    }
    LaunchedEffect(Unit) { if (!model.isUiTest) unlock() }
    Box(Modifier.fillMaxSize().background(K.ink)) {
        GridPaper(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = K.contentX, end = 24.dp, top = 80.dp, bottom = 40.dp)) {
            MarginNote("ZÁROLVA", color = K.redPen, size = 13.sp)
            Spacer(Modifier.height(8.dp))
            Text("Kréta+", style = KFont.condensed(72.sp, K.paper))
            Text("A jegyeid csak a tieid.", style = KFont.semi(18.sp, K.pencil))
            Spacer(Modifier.weight(1f))
            SlabButton("Feloldás") { unlock() }
        }
    }
}
