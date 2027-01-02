package com.example.ui.screens

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.withResumed
import com.example.AppLock
import com.example.LockMethod
import com.example.reelApp
import kotlinx.coroutines.*

private const val STRONG = BiometricManager.Authenticators.BIOMETRIC_STRONG

@Composable
private fun BiometricButton(
    guard: AppLock,
    label: String,
    automatic: Boolean = false,
    success: () -> Unit
) {
    val activity = LocalContext.current as FragmentActivity
    var message by remember { mutableStateOf("") }
    val current by rememberUpdatedState(success)
    var promptSession by remember { mutableIntStateOf(-1) }
    var active by remember { mutableStateOf(false) }
    val prompt = remember(activity) {
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val accepted = active && promptSession == guard.session &&
                        activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                    active = false
                    if (accepted) current()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    active = false
                    message = when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> ""
                        else -> errString.toString()
                    }
                }
            })
    }
    DisposableEffect(prompt) {
        onDispose { if (active) { active = false; prompt.cancelAuthentication() } }
    }
    fun authenticate() {
        if (active || activity.supportFragmentManager.isStateSaved) return
        message = ""
        if (BiometricManager.from(activity).canAuthenticate(STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
            message = "Set up a supported fingerprint or strong face unlock in Android settings first."
        } else {
            promptSession = guard.session
            active = true
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                .setTitle(label).setSubtitle("CrimsonReel")
                .setAllowedAuthenticators(STRONG)
                .setNegativeButtonText(if (automatic) "Use " + guard.method.label else "Cancel").build())
        }
    }
    if (automatic) {
        val session = guard.session
        LaunchedEffect(prompt, session) {
            activity.lifecycle.withResumed {
                if (guard.claimAutomaticPrompt(session)) {
                    // The previous system prompt can disappear while the app is stopped.
                    if (promptSession != session) active = false
                    authenticate()
                }
            }
        }
    }
    OutlinedButton(enabled = !active, onClick = ::authenticate) {
        Icon(Icons.Rounded.Fingerprint, null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
    if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
}

internal fun addDot(path: String, index: Int): String {
    if (index !in 0..8 || index.digitToChar() in path) return path
    val previous = path.lastOrNull()?.digitToInt() ?: return index.toString()
    val dx = index % 3 - previous % 3
    val dy = index / 3 - previous / 3
    val middle = (index + previous) / 2
    return if (dx % 2 == 0 && dy % 2 == 0 && middle.digitToChar() !in path)
        path + middle + index else path + index
}

@Composable
private fun PatternPad(value: String, change: (String) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val latest by rememberUpdatedState(value)
    val update by rememberUpdatedState(change)
    Box(Modifier.widthIn(max = 264.dp).fillMaxWidth().aspectRatio(1f)
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var path = latest
                fun hit(point: Offset) {
                    val step = size.width / 3f
                    for (i in 0..8) {
                        val center = Offset((i % 3 + 0.5f) * step, (i / 3 + 0.5f) * step)
                        if ((center - point).getDistance() < step * 0.37f) {
                            path = addDot(path, i)
                            update(path)
                        }
                    }
                }
                down.consume()
                hit(down.position)
                do {
                    val event = awaitPointerEvent()
                    val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                    hit(finger.position)
                    finger.consume()
                } while (finger.pressed)
            }
        }) {
        Canvas(Modifier.fillMaxSize()) {
            val step = size.width / 3f
            fun center(i: Int) = Offset((i % 3 + 0.5f) * step, (i / 3 + 0.5f) * step)
            value.zipWithNext().forEach { (a,b) ->
                drawLine(accent, center(a.digitToInt()), center(b.digitToInt()), 4.dp.toPx(), StrokeCap.Round)
            }
            for (i in 0..8) {
                val used = i.digitToChar() in value
                if (used) drawCircle(accent.copy(alpha = 0.2f), 19.dp.toPx(), center(i))
                drawCircle(if (used) accent else muted, (if (used) 8 else 6).dp.toPx(), center(i))
            }
        }
        Column(Modifier.fillMaxSize()) {
            repeat(3) { row ->
                Row(Modifier.weight(1f)) {
                    repeat(3) { col ->
                        val i = row * 3 + col
                        Spacer(Modifier.weight(1f).fillMaxHeight().semantics {
                            contentDescription = "Dot " + (i + 1)
                            onClick { change(addDot(value, i)); true }
                        })
                    }
                }
            }
        }
    }
    TextButton(onClick = { change("") }) { Text("Clear pattern") }
}

@Composable
private fun CredentialEntry(
    guard: AppLock, type: LockMethod, creating: Boolean, title: String,
    unlocking: Boolean = false,
    submit: suspend (String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableLongStateOf(guard.waitSeconds()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(wait) {
        if (wait > 0) { delay(1000); wait = guard.waitSeconds() }
    }
    val ready = type.accepts(value) && !busy && wait == 0L
    fun send() {
        if (!ready) return
        val candidate = value
        value = ""
        error = ""
        if (creating && first == null) { first = candidate; return }
        if (creating && first != candidate) {
            first = null
            error = "Entries did not match. Start again."
            return
        }
        val epoch = guard.session
        busy = true
        scope.launch {
            try {
                if (!creating && !guard.verify(candidate)) {
                    error = "Incorrect " + type.label + ". Try again."
                    wait = guard.waitSeconds()
                } else if (epoch == guard.session) submit(candidate)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error = "Unable to use secure storage. Try again."
            } finally { busy = false }
        }
    }
    Text(if (first == null) title else "Confirm your " + type.label, style = MaterialTheme.typography.titleLarge)
    if (type == LockMethod.PIN) {
        OutlinedTextField(value = value, onValueChange = { input ->
            if (input.length <= 12 && input.all { it in '0'..'9' }) value = input
        }, singleLine = true, enabled = !busy && wait == 0L, label = { Text("PIN · 4–12 digits") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { send() }))
    } else {
        Text("Connect at least 4 dots", style = MaterialTheme.typography.bodyMedium)
        PatternPad(value) { value = it }
    }
    if (wait > 0 || error.isNotBlank()) Text(if (wait > 0) "Try again in $wait seconds" else error,
        color = MaterialTheme.colorScheme.error)
    Button(onClick = ::send, enabled = ready, modifier = Modifier.fillMaxWidth()) {
        Text(if (creating && first != null) "Save " + type.label else if (unlocking) "Unlock" else "Continue")
    }
}

@Composable
fun UnlockScreen(guard: AppLock, progress: State<Float>, reduced: Boolean) {
    // Keep the badge anchored when the PIN keyboard slides away during the reveal.
    val bottom = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    val frozenBottom = remember(guard.locked) { bottom }
    val ime = if (guard.locked) WindowInsets.ime else WindowInsets(bottom = frozenBottom)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()
            .windowInsetsPadding(ime).verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            UnlockBadge(progress, reduced)
            Column(
                modifier = Modifier.graphicsLayer {
                    val fade = if (reduced) 0f else unlockPhase(progress.value, 0f, 0.42f)
                    alpha = 1f - fade
                    translationY = 6.dp.toPx() * fade
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("CrimsonReel", style = MaterialTheme.typography.displaySmall)
                if (guard.biometrics) BiometricButton(guard, "Unlock with biometrics", automatic = true) {
                    guard.unlock(guard.session)
                }
                CredentialEntry(guard, guard.method, false, "Enter your " + guard.method.label, unlocking = true) {
                    guard.unlock(guard.session)
                }
            }
        }
    }
}

@Composable
fun SecuritySettings() {
    val guard = reelApp().appLock
    val activity = LocalContext.current as FragmentActivity
    var action by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(false) }
    fun reset() { action = ""; verified = false }
    BackHandler(action.isNotEmpty()) { reset() }
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!guard.enabled) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (action.isEmpty()) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("App lock · " + guard.method.label, style = MaterialTheme.typography.titleLarge)
                    Text("Protect your library and player. Sharing a link to download stays available without unlocking.",
                        style = MaterialTheme.typography.bodyMedium)
                    listOf(LockMethod.PIN, LockMethod.PATTERN).forEach { type ->
                        OutlinedButton(onClick = { action = type.name }, modifier = Modifier.fillMaxWidth()) {
                            Text((if (guard.method == type) "Change " else "Set up ") + type.label)
                        }
                    }
                    if (guard.enabled) {
                        OutlinedButton(onClick = { action = "bio" }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (guard.biometrics) "Disable biometrics" else "Enable biometrics")
                        }
                        Button(onClick = { guard.lock() }, modifier = Modifier.fillMaxWidth()) { Text("Lock now") }
                        TextButton(onClick = { action = "off" }) { Text("Turn off app lock", color = MaterialTheme.colorScheme.error) }
                    } else Text("Set a PIN or pattern first. You can then add Android biometrics.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    if (guard.enabled && !verified) {
                        CredentialEntry(guard, guard.method, false, "Confirm current " + guard.method.label) {
                            when {
                                action == "off" -> { guard.configure(LockMethod.NONE, ""); reset() }
                                action == "bio" && guard.biometrics -> { guard.changeBiometrics(false); reset() }
                                else -> verified = true
                            }
                        }
                    } else if (action == "bio") {
                        Text("Keep your " + guard.method.label + " as a fallback.")
                        BiometricButton(guard, "Enable biometrics") { guard.changeBiometrics(true); reset() }
                    } else {
                        val type = LockMethod.valueOf(action)
                        Text("Remember this " + type.label + ". There is no email reset.", style = MaterialTheme.typography.bodySmall)
                        key(type) {
                            CredentialEntry(guard, type, true, "Choose a " + type.label) {
                                guard.configure(type, it)
                                reset()
                            }
                        }
                    }
                    TextButton(onClick = ::reset) { Text("Cancel") }
                }
            }
        }
        if (guard.enabled && action.isEmpty()) {
            val times = listOf(0, 15, 30, 60, 300, 900, 1800)
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    Choices("Lock after leaving the app", times.indexOf(guard.timeout),
                        listOf("Immediately", "15 sec", "30 sec", "1 min", "5 min", "15 min", "30 min")) {
                        guard.changeTimeout(times[it])
                    }
                    Text("Restarting the app process always requires unlocking.", Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("App lock protects access inside CrimsonReel. Files in shared folders can still be opened in other apps.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
