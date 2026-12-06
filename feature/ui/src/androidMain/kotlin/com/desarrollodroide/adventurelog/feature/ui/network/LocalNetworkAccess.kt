package com.desarrollodroide.adventurelog.feature.ui.network

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress

/**
 * Android 17: an app that targets it reaches nothing on the local network - a server at
 * 192.168.x.x, which is where a self-hosted one usually is - until the user grants
 * ACCESS_LOCAL_NETWORK. A blocked connection does not fail, it times out, and the app said
 * "Can't reach the server" beside a browser that had the same address open.
 */
private const val LOCAL_NETWORK_PERMISSION_SDK = 37

/** Earlier Androids have no such permission and nothing to ask: the network is simply there. */
fun hasLocalNetworkAccess(context: Context): Boolean =
    Build.VERSION.SDK_INT < LOCAL_NETWORK_PERMISSION_SDK ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
        PackageManager.PERMISSION_GRANTED

/**
 * Whether [serverUrl] leads to the local network, looking its name up if it has one. The lookup
 * gets [lookupTimeoutMs] and no more: it stands between the user and what they asked for.
 */
suspend fun pointsAtLocalNetwork(serverUrl: String?, lookupTimeoutMs: Long = 2_000): Boolean =
    pointsAtLocalNetwork(serverUrl) { host ->
        // The lookup blocks and cannot be cancelled, so the wait is what gets the time limit.
        val lookup = CoroutineScope(Dispatchers.IO).async {
            InetAddress.getAllByName(host).map { it.address }
        }
        withTimeoutOrNull(lookupTimeoutMs) { lookup.await() }.orEmpty()
    }

/** The app's standing with the local network, and the way to ask the user for it. */
@Stable
class LocalNetworkAccess internal constructor(private val isGranted: () -> Boolean) {
    internal var launch: () -> Unit = {}
    private val waiting = mutableListOf<(Boolean) -> Unit>()

    val granted: Boolean get() = isGranted()

    /**
     * Shows Android's question unless it is already answered with a yes; [then] hears the answer
     * either way. After two refusals Android stops showing it and answers no by itself.
     *
     * One question at a time: a request made while it is on screen joins it. Launching again would
     * be answered "no" at once, and the first asker would never hear what the user said.
     */
    fun request(then: (granted: Boolean) -> Unit) {
        if (granted) {
            then(true)
            return
        }
        waiting += then
        if (waiting.size == 1) launch()
    }

    internal fun answered(isGranted: Boolean) {
        val askers = waiting.toList()
        waiting.clear()
        askers.forEach { it(isGranted) }
    }
}

@Composable
fun rememberLocalNetworkAccess(): LocalNetworkAccess {
    val context = LocalContext.current
    val access = remember(context) { LocalNetworkAccess { hasLocalNetworkAccess(context) } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        access.answered(it)
    }
    access.launch = { launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }
    return access
}

/**
 * Holds [content] back while the user answers for the local network, when the server the app is
 * signed in to is on it. Someone who signed in before Android 17 never sees the sign-in screen
 * again, and without this the app would open on a Home that cannot load.
 *
 * A refusal is told what it costs and where to change it - Android stops asking after the second
 * one - and then the app opens all the same, as it does on anything else: no stored server, a
 * public one, a failed lookup. The app shows its own errors, and a closed gate would hide them.
 */
@Composable
fun LocalNetworkGate(storedServerUrl: suspend () -> String?, content: @Composable () -> Unit) {
    val access = rememberLocalNetworkAccess()
    var open by remember { mutableStateOf(access.granted) }
    var refused by remember { mutableStateOf(false) }

    if (open) {
        content()
        return
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    if (refused) {
        val context = LocalContext.current
        // Back from the phone's settings with the permission given: nothing left to say.
        LifecycleResumeEffect(Unit) {
            if (access.granted) open = true
            onPauseOrDispose {}
        }
        AlertDialog(
            onDismissRequest = { open = true },
            title = { Text("Your server is on the local network") },
            text = {
                Text(
                    "Android only lets AdventureLog reach it with the Nearby devices permission. " +
                        "Without it, nothing will load."
                )
            },
            confirmButton = {
                Button(onClick = { openAppSettings(context) }, shapes = ButtonDefaults.shapes()) {
                    Text("Open settings")
                }
            },
            dismissButton = { TextButton(onClick = { open = true }) { Text("Not now") } },
        )
        return
    }
    LaunchedEffect(Unit) {
        val local = try {
            pointsAtLocalNetwork(storedServerUrl(), lookupTimeoutMs = 1_000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (local) access.request { granted -> if (granted) open = true else refused = true } else open = true
    }
}

private fun openAppSettings(context: Context) {
    val settings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(settings) }
}
