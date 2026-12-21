package id.kasaku.app.ui.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.theme.MemphisTheme

@Composable
fun AppLockOverlay(
    onVerifyPin: (String) -> Boolean,
    onDeviceCredentialUnlocked: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val isId = MemphisTheme.strings.language == AppLanguage.ID
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var hasError by remember { mutableStateOf(false) }

    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val canUseDeviceCredential = keyguard?.isDeviceSecure == true

    val credentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onDeviceCredentialUnlocked()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = if (isId) "Kasaku Terkunci" else "Kasaku Locked",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
            Text(
                text = if (isId) "Masukkan PIN 4-6 digit untuk membuka" else "Enter your 4-6 digit PIN to unlock",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedInk,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val dots = maxOf(4, pin.length).coerceAtMost(6)
                repeat(dots) { idx ->
                    val filled = idx < pin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) colors.yellow else colors.surface)
                            .border(2.dp, colors.border, CircleShape),
                    )
                }
            }

            if (hasError) {
                Text(
                    text = if (isId) "PIN salah, coba lagi." else "Incorrect PIN, try again.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = memphisDestructiveInk(),
                )
            }

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "OK"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { key ->
                            val bg = when (key) {
                                "OK" -> colors.teal
                                "C" -> colors.coral
                                else -> colors.surface
                            }
                            val fg = if (key == "OK" || key == "C") colors.onMemphisAccent else colors.ink
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(bg)
                                    .border(2.dp, colors.border, RoundedCornerShape(18.dp))
                                    .clickable {
                                        hasError = false
                                        when (key) {
                                            "C" -> pin = ""
                                            "OK" -> {
                                                if (!onVerifyPin(pin)) {
                                                    hasError = true
                                                    pin = ""
                                                }
                                            }
                                            else -> {
                                                if (pin.length < 6) {
                                                    pin += key
                                                    if (pin.length == 4 && onVerifyPin(pin)) {
                                                        pin = ""
                                                    }
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = key,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = fg,
                                )
                            }
                        }
                    }
                }
            }

            if (canUseDeviceCredential) {
                Spacer(modifier = Modifier.height(4.dp))
                MemphisButton(
                    onClick = {
                        @Suppress("DEPRECATION")
                        val intent = keyguard?.createConfirmDeviceCredentialIntent(
                            if (isId) "Buka Kasaku" else "Unlock Kasaku",
                            if (isId) "Gunakan sidik jari, wajah, atau kunci layar HP" else "Use biometrics or screen lock",
                        )
                        if (intent != null) {
                            runCatching { credentialLauncher.launch(intent) }
                        }
                    },
                    containerColor = colors.periwinkle,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (isId) "BIOMETRIK / KUNCI HP" else "BIOMETRIC / DEVICE LOCK",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }
            }
        }
    }
}
