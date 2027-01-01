package com.valarie.android.clock.ui.sound

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.valarie.android.clock.data.ClockSettings
import com.valarie.android.clock.data.ClockStore
import com.valarie.android.clock.ui.sheets.SILENT
import com.valarie.android.clock.ui.theme.ClockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DEFAULT_KEY = "default"

/** Full-screen alarm sound picker. A null sound means the phone's default alarm. */
class AlarmSoundActivity : ComponentActivity() {

    private var player: MediaPlayer? = null
    private var playing by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemDefault = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString()
        val initial = intent.getStringExtra(EXTRA_SOUND_URI)
            ?.takeUnless { sameSound(it, systemDefault) }
        val store = ClockStore(applicationContext)

        setContent {
            val settings by store.settings.collectAsStateWithLifecycle(initialValue = ClockSettings())
            ClockTheme(settings.theme) { Screen(initial) }
        }
    }

    override fun onStop() {
        stopPreview()
        super.onStop()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Screen(initial: String?) {
        var selected by rememberSaveable { mutableStateOf(initial) }
        var custom by rememberSaveable {
            mutableStateOf(initial?.takeIf { isDocument(it) })
        }
        val sounds by produceState(emptyList<Pair<String, String>>()) {
            value = withContext(Dispatchers.IO) { deviceSounds() }
        }

        val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                // Without this the alarm service loses access once this screen closes.
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                stopPreview()
                custom = uri.toString()
                selected = uri.toString()
            }
        }

        fun choose(value: String?) {
            stopPreview()
            selected = value
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Alarm Sound") },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    },
                    actions = {
                        FilledTonalButton(
                            onClick = {
                                setResult(RESULT_OK, Intent().putExtra(EXTRA_SOUND_URI, selected))
                                finish()
                            },
                            modifier = Modifier.padding(end = 12.dp),
                        ) { Text("Apply") }
                    },
                )
            },
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
            ) {
                item { PreviewCard(selected, sounds) }

                item {
                    Header("Your Audio")
                    Surface(
                        onClick = { chooser.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text("Choose audio file", style = MaterialTheme.typography.titleMedium)
                                Text("From your device", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    custom?.let { uri ->
                        val name = remember(uri) { soundTitle(this@AlarmSoundActivity, uri) }
                        SoundRow(name, null, selected == uri, uri, { choose(uri) })
                    }
                }

                item {
                    Header("Default & Silent")
                    SoundRow(
                        "Default alarm sound", "Follows your phone’s alarm ringtone",
                        selected == null, null, { choose(null) },
                    )
                    SoundRow(
                        "Silent", "No alarm ringtone",
                        selected == SILENT, SILENT, { choose(SILENT) },
                    )
                    Header("Device Sounds")
                }

                items(sounds) { (uri, name) ->
                    SoundRow(name, null, sameSound(selected, uri), uri, { choose(uri) })
                }
            }
        }
    }

    @Composable
    private fun PreviewCard(selected: String?, sounds: List<Pair<String, String>>) {
        val device = sounds.firstOrNull { sameSound(it.first, selected) }
        val title = when (selected) {
            null -> "Default alarm sound"
            SILENT -> "Silent"
            else -> device?.second ?: remember(selected) { soundTitle(this, selected) }
        }
        val subtitle = when {
            selected == null -> "Device default"
            selected == SILENT -> "No alarm ringtone"
            isDocument(selected) -> "Your audio"
            else -> "Device sound"
        }
        val isPlaying = playing == (selected ?: DEFAULT_KEY)
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                    }
                    FilledIconButton(
                        onClick = { toggle(selected) },
                        enabled = selected != SILENT,
                        modifier = Modifier.size(64.dp),
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            if (isPlaying) "Stop preview" else "Play preview",
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repeat(11) { i ->
                        Box(
                            Modifier.padding(end = 4.dp).width(3.dp)
                                .height(if (i % 3 == 0) 9.dp else 14.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Text("Preview selected sound", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    @Composable
    private fun Header(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, top = 24.dp, bottom = 10.dp),
        )
    }

    /** [value] is what gets previewed; null is the default alarm. */
    @Composable
    private fun SoundRow(
        name: String,
        detail: String?,
        checked: Boolean,
        value: String?,
        onSelect: () -> Unit,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (checked) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                )
                .clickable(onClick = onSelect)
                .heightIn(min = 72.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = checked, onClick = onSelect)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
            if (value != SILENT) {
                val isPlaying = playing == (value ?: DEFAULT_KEY)
                IconButton(onClick = { toggle(value) }) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        if (isPlaying) "Stop $name" else "Play $name",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    private fun toggle(value: String?) {
        val key = value ?: DEFAULT_KEY
        val wasPlaying = playing == key
        stopPreview()
        if (wasPlaying || value == SILENT) return
        runCatching {
            val next = MediaPlayer()
            player = next
            next.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
            next.setDataSource(
                this,
                value?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            )
            next.setOnCompletionListener { stopPreview() }
            next.prepare()
            next.start()
            playing = key
        }.onFailure {
            stopPreview()
            Toast.makeText(this, "Can’t play this sound", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopPreview() {
        player?.release()
        player = null
        playing = null
    }

    private fun deviceSounds(): List<Pair<String, String>> = runCatching {
        val manager = RingtoneManager(applicationContext)
        manager.setType(RingtoneManager.TYPE_ALARM)
        val cursor = manager.cursor
        buildList {
            while (cursor.moveToNext()) {
                val uri = manager.getRingtoneUri(cursor.position).toString()
                add(uri to cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX))
            }
        }
    }.getOrDefault(emptyList())

    /** Ringtone URIs can differ only in their ?title= query, so compare without it. */
    private fun sameSound(a: String?, b: String?): Boolean =
        a?.substringBefore('?') == b?.substringBefore('?')

    private fun isDocument(uri: String): Boolean =
        uri != SILENT && DocumentsContract.isDocumentUri(this, Uri.parse(uri))

    companion object {
        const val EXTRA_SOUND_URI = "soundUri"

        fun intent(context: Context, soundUri: String?): Intent =
            Intent(context, AlarmSoundActivity::class.java).putExtra(EXTRA_SOUND_URI, soundUri)
    }
}

/** A readable name for a stored sound: the file name for picked audio, else the ringtone title. */
fun soundTitle(context: Context, uri: String): String = runCatching {
    val parsed = Uri.parse(uri)
    if (DocumentsContract.isDocumentUri(context, parsed)) {
        context.contentResolver
            .query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } else {
        RingtoneManager.getRingtone(context, parsed)?.getTitle(context)
    }
}.getOrNull() ?: "Unavailable sound"
