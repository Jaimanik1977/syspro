package com.jemcik.jemrec

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jemcik.jemrec.capture.DebugNotificationCleaner
import com.jemcik.jemrec.recorder.BackgroundKill
import com.jemcik.jemrec.recorder.RecorderLifecycle
import com.jemcik.jemrec.recorder.Trigger
import com.jemcik.jemrec.ui.MainScreen
import com.jemcik.jemrec.ui.theme.JemRecTheme
import com.jemcik.jemrec.ui.theme.Looks

class MainActivity : ComponentActivity() {

    // CHANGE THIS TO YOUR PASSWORD / PIN
    private val appPin = "57674"

    private var isUnlocked by mutableStateOf(false)
    private var skipNextLock = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && !isTaskRoot && intent?.action == Intent.ACTION_MAIN &&
            intent.hasCategory(Intent.CATEGORY_LAUNCHER) && overJemRec()
        ) {
            finish()
            return
        }
        enableEdgeToEdge()

        cameIn()

        if (savedInstanceState == null) DeepLink.offer(this, intent)

        setContent {
            val look by Looks.changes(this).collectAsState()
            JemRecTheme(look) {
                Box(modifier = Modifier.fillMaxSize()) {
                    MainScreen()
                    if (!isUnlocked) {
                        PasswordLockScreen(
                            correctPin = appPin,
                            onUnlocked = { isUnlocked = true }
                        )
                    }
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        skipNextLock = true
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onStop() {
        super.onStop()
        if (skipNextLock) {
            skipNextLock = false
        } else {
            // Automatically re-locks the screen whenever you exit or minimize the app
            isUnlocked = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!DeepLink.leadsElsewhere(intent)) cameIn()
        DeepLink.offer(this, intent)
    }

    private fun overJemRec(): Boolean = runCatching {
        val home = ComponentName(this, MainActivity::class.java)
        getSystemService(ActivityManager::class.java).appTasks.any { task ->
            task.taskInfo?.let { it.taskId == taskId && it.baseActivity == home } == true
        }
    }.getOrDefault(false)

    private fun cameIn() {
        if (RecorderLifecycle.goes(this, Trigger.APP_OPEN)) RecorderLifecycle.arm(this, Trigger.APP_OPEN)
        DebugNotificationCleaner.apply(this)

        val app = applicationContext
        Thread({ BackgroundKill.checkOwnRecords(app, "on open") }, "jemrec-killcheck").start()
    }

    companion object {
        fun open(context: Context): Intent =
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
    }
}


@Composable
private fun PasswordLockScreen(
    correctPin: String,
    onUnlocked: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Enter Password",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = entered,
                onValueChange = {
                    entered = it
                    isError = false
                    if (it == correctPin) {
                        onUnlocked()
                    }
                },
                label = { Text("Password") },
                singleLine = true,
                isError = isError,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (entered == correctPin) {
                            onUnlocked()
                        } else {
                            isError = true
                            entered = ""
                        }
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (isError) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Incorrect password",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    if (entered == correctPin) {
                        onUnlocked()
                    } else {
                        isError = true
                        entered = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Unlock")
            }
        }
    }
}
