package com.vishruth.linq.share

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.vishruth.linq.LinqApplication
import com.vishruth.linq.MainActivity
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.share.ImportSummary
import com.vishruth.linq.platform.share.ShareIntentParser
import com.vishruth.linq.platform.share.ShareParseResult
import com.vishruth.linq.platform.share.ShareRequest
import com.vishruth.linq.platform.share.SharedFileInput
import com.vishruth.linq.platform.share.SharedStream
import com.vishruth.linq.platform.share.SharedText
import com.vishruth.linq.platform.share.sharedFileInput
import com.vishruth.linq.ui.Strings
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Invisible target of the system share sheet. Saves shared text, images and files as PENDING items, nudges the
 * sync engine and finishes; it never brings the main app to the front (except to pair). Works on a cold start: the
 * Application builds the container before this activity is created.
 *
 * Streams: every URI is opened here, while this activity still holds the read grant, then the copying continues in
 * the application scope after the activity has finished (an open stream stays readable).
 */
class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val container = app.graph.container
            val request = withContext(container.dispatchers.io) { intent.toShareRequest(contentResolver) }
            when (val result = ShareIntentParser.parse(request)) {
                is ShareParseResult.Texts -> whenPaired { saveTexts(result.items) }
                is ShareParseResult.Streams -> whenPaired { saveStreams(result) }
                ShareParseResult.Blank -> done(Strings.SHARE_NOTHING)
                ShareParseResult.TooLarge -> done(Strings.SHARE_TOO_LARGE)
                ShareParseResult.Unsupported -> finish()
            }
        }
    }

    private val app get() = application as LinqApplication

    /** Runs [action] when the phone is paired, otherwise opens the app to pair. */
    private suspend fun whenPaired(action: suspend () -> Unit) {
        val pairing = app.graph.container.phonePairing ?: return finish()
        if (pairing.pairingState.first() !is PairingState.Paired) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            done(Strings.SHARE_PAIR_FIRST)
            return
        }
        action()
    }

    private suspend fun saveTexts(texts: List<SharedText>) {
        insertTexts(texts)
        app.graph.sync.kick()
        done(sentMessage(app.graph.sync.state.value))
    }

    private suspend fun insertTexts(texts: List<SharedText>) {
        val container = app.graph.container
        val now = container.clock.nowMillis()
        withContext(container.dispatchers.io) {
            texts.forEachIndexed { index, shared ->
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
    }

    private suspend fun saveStreams(result: ShareParseResult.Streams) {
        val graph = app.graph
        val container = graph.container
        if (result.texts.isNotEmpty()) insertTexts(result.texts)
        val inputs = withContext(container.dispatchers.io) { result.streams.map { open(it) } }
        val appContext = applicationContext
        val hadText = result.texts.isNotEmpty()
        finish()
        container.scope.launch {
            val summary = graph.shareImporter.import(inputs)
            if (summary.saved > 0 || hadText) graph.sync.kick()
            val message = summary.message(graph.sync.state.value)
            withContext(container.dispatchers.main) {
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Opens one shared stream. A URI that cannot be read gives an input without a source (counted as failed). */
    private fun open(stream: SharedStream): SharedFileInput {
        val source = try {
            contentResolver.openInputStream(stream.uri.toUri())
        } catch (_: SecurityException) {
            null
        } catch (_: FileNotFoundException) {
            null
        } catch (_: IOException) {
            null
        }
        return sharedFileInput(stream.displayName, stream.mimeType, source)
    }

    private fun done(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}

private fun ImportSummary.message(connection: ConnectionState): String = when {
    tooLarge > 0 -> Strings.fileTooLarge(tooLargeNames.joinToString(", "))
    empty > 0 -> Strings.SHARE_EMPTY
    failed > 0 -> Strings.SHARE_READ_FAILED
    else -> sentMessage(connection)
}

private fun sentMessage(connection: ConnectionState): String =
    if (connection == ConnectionState.CONNECTED) Strings.SHARE_SENT else Strings.SHARE_SAVED_OFFLINE

/** Reads the intent; the content resolver calls (type, name) run off the main thread. */
private fun Intent.toShareRequest(resolver: ContentResolver): ShareRequest {
    val texts = when (action) {
        Intent.ACTION_SEND_MULTIPLE ->
            getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)?.map { it.toString() }
                ?: listOfNotNull(getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
        else -> listOfNotNull(getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
    }
    val streams = streamUris().map { uri ->
        val name = resolver.displayNameOrNull(uri)
        SharedStream(uri.toString(), resolver.typeOrNull(uri) ?: typeFromExtension(name), name)
    }
    return ShareRequest(action = action, mimeType = type, texts = texts, streams = streams)
}

/** `EXTRA_STREAM` (one URI for SEND, a list for SEND_MULTIPLE), else the URIs in the ClipData. Only content URIs. */
private fun Intent.streamUris(): List<Uri> {
    val extras = when (action) {
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> listOfNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
    }
    val uris = extras.ifEmpty {
        val clip = clipData ?: return@ifEmpty emptyList()
        (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }
    return uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
}

private fun ContentResolver.typeOrNull(uri: Uri): String? = try {
    getType(uri)
} catch (_: SecurityException) {
    null
}

private fun ContentResolver.displayNameOrNull(uri: Uri): String? = try {
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
    }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private fun typeFromExtension(name: String?): String? {
    val extension = name?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
}
