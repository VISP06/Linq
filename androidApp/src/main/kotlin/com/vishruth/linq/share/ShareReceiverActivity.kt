package com.vishruth.linq.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.vishruth.linq.LinqApplication
import com.vishruth.linq.MainActivity
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.share.ShareIntentParser
import com.vishruth.linq.platform.share.ShareParseResult
import com.vishruth.linq.platform.share.ShareRequest
import com.vishruth.linq.ui.Strings
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Invisible target of the system share sheet. Saves shared text as PENDING items, nudges the sync engine and
 * finishes; it never brings the main app to the front (except to pair). Works on a cold start: the Application
 * builds the container before this activity is created.
 */
class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val result = ShareIntentParser.parse(intent.toShareRequest())
        when (result) {
            is ShareParseResult.Texts -> save(result)
            ShareParseResult.Blank -> done(Strings.SHARE_NOTHING)
            ShareParseResult.TooLarge -> done(Strings.SHARE_TOO_LARGE)
            ShareParseResult.FilesNotSupported -> done(Strings.SHARE_FILES_LATER)
            ShareParseResult.Unsupported -> finish()
        }
    }

    private fun save(result: ShareParseResult.Texts) {
        val app = application as LinqApplication
        val container = app.graph.container
        val pairing = container.phonePairing ?: return finish()
        lifecycleScope.launch {
            if (pairing.pairingState.first() !is PairingState.Paired) {
                startActivity(Intent(this@ShareReceiverActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                done(Strings.SHARE_PAIR_FIRST)
                return@launch
            }
            val now = container.clock.nowMillis()
            withContext(container.dispatchers.io) {
                result.items.forEachIndexed { index, shared ->
                    container.repository.insert(
                        Item(
                            id = Uuid.random().toString(),
                            createdAt = now + index,
                            source = container.localSource,
                            type = shared.type,
                            text = shared.text,
                            syncStatus = SyncStatus.PENDING,
                        ),
                    )
                }
            }
            app.graph.sync.kick()
            val connected = app.graph.sync.state.value == ConnectionState.CONNECTED
            done(if (connected) Strings.SHARE_SENT else Strings.SHARE_SAVED_OFFLINE)
        }
    }

    private fun done(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}

private fun Intent.toShareRequest(): ShareRequest {
    val texts = when (action) {
        Intent.ACTION_SEND_MULTIPLE ->
            getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)?.map { it.toString() }
                ?: listOfNotNull(getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
        else -> listOfNotNull(getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
    }
    return ShareRequest(action = action, mimeType = type, texts = texts, hasStream = hasStream())
}

/** A stream extra means an image or file share; only its presence matters here. */
private fun Intent.hasStream(): Boolean = hasExtra(Intent.EXTRA_STREAM)
