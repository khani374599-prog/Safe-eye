package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.service.EyeSafetyMonitorService
import com.example.ui.components.PinVerificationDialog
import com.example.ui.theme.KidsEyeSafetyTheme
import kotlinx.coroutines.launch

class BlockedAppActivity : ComponentActivity() {

    private var reasonState by mutableStateOf(REASON_BLOCKED_APP)
    private var appNameState by mutableStateOf("This app")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        reasonState = intent.getStringExtra(EXTRA_REASON) ?: REASON_BLOCKED_APP
        appNameState = intent.getStringExtra(EXTRA_APP_NAME) ?: "This app"
        val app = application as EyeSafetyApplication

        setContent {
            KidsEyeSafetyTheme {
                var showPinDialog by remember { mutableStateOf(false) }
                val reason = reasonState
                val blockedAppName = appNameState
                val isParentalOnlyLock = reason == REASON_TOO_CLOSE_PARENTAL_LOCK

                BackHandler {
                    if (!isParentalOnlyLock) {
                        goToDeviceHome()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.widthIn(max = 440.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_eye_break_rest),
                                contentDescription = "Eye rest lock",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(20.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Locked",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val titleText = when (reason) {
                                REASON_DAILY_LIMIT -> stringResource(R.string.daily_limit_reached_title)
                                REASON_BEDTIME -> stringResource(R.string.bedtime_lock_title)
                                REASON_TOO_CLOSE, REASON_TOO_CLOSE_PARENTAL_LOCK -> stringResource(R.string.too_close_locked_title)
                                else -> stringResource(R.string.blocked_app_title)
                            }
                            val subtitleText = when (reason) {
                                REASON_DAILY_LIMIT -> "Today's screen time limit has been reached. Let's give your eyes a break!"
                                REASON_BEDTIME -> "It's bedtime quiet hours. Screen access is paused until morning."
                                REASON_TOO_CLOSE_PARENTAL_LOCK -> stringResource(R.string.too_close_parental_unlock_only)
                                REASON_TOO_CLOSE -> "The phone was held too close to your eyes. Hold it at a safe distance to continue."
                                else -> "$blockedAppName is locked by Parent Controls to protect healthy screen habits."
                            }
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(22.dp))
                            if (isParentalOnlyLock) {
                                Button(
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("lock_parent_unlock_button")
                                ) {
                                    Text(stringResource(R.string.unlock_with_parent_pin))
                                }
                            } else {
                                Button(
                                    onClick = { goToDeviceHome() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("lock_return_home_button")
                                ) {
                                    Text(stringResource(R.string.return_home))
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("lock_parent_unlock_button")
                                ) {
                                    Text(stringResource(R.string.parent_unlock_15m))
                                }
                            }
                        }
                    }
                }

                if (showPinDialog) {
                    PinVerificationDialog(
                        securityQuestion = app.latestPreferences.securityQuestion,
                        onVerifyPin = { pin -> app.repository.preferences.verifyPin(pin) },
                        onVerifyRecoveryAnswer = { ans -> app.repository.preferences.verifySecurityAnswer(ans) },
                        onResetPinWithRecovery = { newPin ->
                            lifecycleScope.launch {
                                app.repository.preferences.updatePinOnly(newPin)
                            }
                        },
                        onDismiss = { showPinDialog = false },
                        onSuccess = {
                            lifecycleScope.launch {
                                if (isParentalOnlyLock) {
                                    app.repository.preferences.setPendingParentalUnlock(false)
                                    EyeSafetyMonitorService.notifyParentalUnlocked(this@BlockedAppActivity)
                                } else {
                                    app.repository.preferences.grantTemporaryUnlock(15)
                                }
                                showPinDialog = false
                                finish()
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reasonState = intent.getStringExtra(EXTRA_REASON) ?: REASON_BLOCKED_APP
        appNameState = intent.getStringExtra(EXTRA_APP_NAME) ?: "This app"
    }

    private fun goToDeviceHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(homeIntent) }
        finish()
    }

    companion object {
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val REASON_BLOCKED_APP = "BLOCKED_APP"
        const val REASON_DAILY_LIMIT = "DAILY_LIMIT"
        const val REASON_BEDTIME = "BEDTIME"
        const val REASON_TOO_CLOSE = "TOO_CLOSE"
        const val REASON_TOO_CLOSE_PARENTAL_LOCK = "TOO_CLOSE_PARENTAL_LOCK"
    }
}
