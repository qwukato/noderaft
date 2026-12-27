// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.maket.data.AppLifecycle
import app.maket.platform.AndroidBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingPick: CompletableDeferred<Uri?>? = null
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pendingPick?.complete(uri)
        pendingPick = null
    }

    private var pendingDoc: CompletableDeferred<Uri?>? = null
    private val docPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingDoc?.complete(uri)
        pendingDoc = null
    }

    private var pendingMulti: CompletableDeferred<List<Uri>>? = null
    private val multiPicker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        pendingMulti?.complete(uris)
        pendingMulti = null
    }

    private var pendingDocs: CompletableDeferred<List<Uri>>? = null
    private val docsPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingDocs?.complete(uris)
        pendingDocs = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidBridge.appContext = applicationContext
        AndroidBridge.view = window.decorView
        AndroidBridge.launchPicker = { deferred ->
            pendingPick?.complete(null)
            pendingPick = deferred
            try {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (e: Exception) {
                deferred.complete(null)
                pendingPick = null
            }
        }
        AndroidBridge.launchDocPicker = { types, deferred ->
            pendingDoc?.complete(null)
            pendingDoc = deferred
            try {
                docPicker.launch(types.toTypedArray())
            } catch (e: Exception) {
                deferred.complete(null)
                pendingDoc = null
            }
        }
        AndroidBridge.launchMultiPicker = { deferred ->
            pendingMulti?.complete(emptyList())
            pendingMulti = deferred
            try {
                multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (e: Exception) {
                deferred.complete(emptyList())
                pendingMulti = null
            }
        }
        AndroidBridge.launchDocsPicker = { types, deferred ->
            pendingDocs?.complete(emptyList())
            pendingDocs = deferred
            try {
                docsPicker.launch(types.toTypedArray())
            } catch (e: Exception) {
                deferred.complete(emptyList())
                pendingDocs = null
            }
        }
        setContent { App() }
        // The same intent comes back when the app is reopened from the recents or made anew after its process was closed:
        // that file is here already, opening it each time would bring it back over whatever was done since
        if (savedInstanceState == null && (intent?.flags ?: 0) and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handleOpen(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    /** A .noderaft file opened or shared from another app (Telegram, Files, a browser…). */
    private fun handleOpen(intent: android.content.Intent?) {
        intent ?: return
        val uri: Uri = when (intent.action) {
            android.content.Intent.ACTION_VIEW -> intent.data
            android.content.Intent.ACTION_SEND -> @Suppress("DEPRECATION") (intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM) as? Uri) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            else -> null
        } ?: return
        intent.action = null
        val files = app.maket.ui.home.IncomingFiles
        files.busy = true
        ioScope.launch {
            val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            val name = runCatching { contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            kotlinx.coroutines.withContext(Dispatchers.Main) { files.busy = false; if (bytes == null) files.notOurs() else files.offer(bytes, name) }
        }
    }

    override fun onStop() {
        super.onStop()
        app.maket.data.TimeSpent.away = true
        ioScope.launch { AppLifecycle.flush() }
        app.maket.editor.VideoStage.playing?.background(true)
    }

    override fun onStart() {
        super.onStart()
        app.maket.data.TimeSpent.away = false
        app.maket.editor.VideoStage.playing?.background(false)
    }

    override fun onDestroy() {
        if (AndroidBridge.launchPicker != null && isFinishing) AndroidBridge.launchPicker = null
        super.onDestroy()
    }
}
