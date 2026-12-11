/*
 * Tokito Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components.chat

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.tokito.ChatLink
import com.movtery.zalithlauncher.tokito.ChatMessage
import com.movtery.zalithlauncher.tokito.ChatRoom
import com.movtery.zalithlauncher.tokito.TokitoChat
import com.movtery.zalithlauncher.tokito.TokitoChatVoice
import com.movtery.zalithlauncher.ui.components.FpsGreen
import com.movtery.zalithlauncher.ui.components.FpsRed
import com.movtery.zalithlauncher.ui.components.FpsYellow
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.pixel.PixelAwareDialog as Dialog
import java.text.DateFormat
import java.util.Date

private enum class ChatDialog { CREATE, JOIN, CHANNEL, INFO }

/**
 * Plag Launcher: the friends chat. The same panel is used in the window of the home screen and in the tab of the game
 * menu. The engine is [TokitoChat] (servers by code, channels, encrypted messages, short voice messages).
 */

/** How many messages of friends were not read yet (the badge of the Chat tile). It also connects the chat. */
@Composable
fun rememberTokitoChatUnread(): State<Int> {
    val context = LocalContext.current
    LaunchedEffect(Unit) { TokitoChat.start(context) }
    return remember { derivedStateOf { TokitoChat.totalUnread } }
}

/** The chat as a tab of the menu inside the game */
@Composable
fun TokitoChatGameTab(modifier: Modifier = Modifier, playerName: String? = null) {
    TokitoChatPanel(modifier = modifier, playerName = playerName)
}

/** The window of the friends chat (home screen) */
@Composable
fun TokitoChatDialog(onDismiss: () -> Unit) {
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 860.dp)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(PlagCorners.of(28.dp)),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        modifier = Modifier.size(22.dp),
                        painter = painterResource(R.drawable.ic_stream_chat),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                        text = stringResource(R.string.home_chat),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Icon(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .padding(8.dp)
                            .size(22.dp),
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null
                    )
                }
                TokitoChatPanel(modifier = Modifier.weight(1f), playerName = account?.username)
            }
        }
    }
}

@Composable
fun TokitoChatPanel(modifier: Modifier = Modifier, playerName: String? = null) {
    val context = LocalContext.current
    val me = playerName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_default_name)
    LaunchedEffect(Unit) { TokitoChat.start(context) }

    val rooms = TokitoChat.rooms
    var selectedCode by remember { mutableStateOf<String?>(null) }
    var channelName by remember { mutableStateOf("geral") }
    var dialog by remember { mutableStateOf<ChatDialog?>(null) }

    //the server that is open is always one that exists
    val room = rooms.firstOrNull { it.code == selectedCode } ?: rooms.firstOrNull()
    val channel = room?.channels?.firstOrNull { it == channelName } ?: room?.channels?.firstOrNull() ?: "geral"

    //what arrives in the server that is open is not counted as unread; what was waiting is cleared when it opens
    DisposableEffect(room?.code) {
        val code = room?.code
        TokitoChat.viewing = code
        if (code != null) TokitoChat.unread.remove(code)
        onDispose { if (TokitoChat.viewing == code) TokitoChat.viewing = null }
    }

    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinkDot(TokitoChat.link)
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(rooms.toList(), key = { it.code }) { r ->
                    val count = TokitoChat.unread[r.code] ?: 0
                    FilterChip(
                        selected = r.code == room?.code,
                        onClick = { selectedCode = r.code },
                        label = { Text(text = if (count > 0) "${r.label} ($count)" else r.label, maxLines = 1) }
                    )
                }
            }
            TextButton(shape = PlagCorners.buttonShape, onClick = { dialog = ChatDialog.CREATE }) { Text(stringResource(R.string.chat_create)) }
            TextButton(shape = PlagCorners.buttonShape, onClick = { dialog = ChatDialog.JOIN }) { Text(stringResource(R.string.chat_join)) }
        }

        if (room == null) {
            ChatEmpty(modifier = Modifier
                .weight(1f)
                .fillMaxWidth())
        } else {
            ChatRoomView(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                room = room,
                channel = channel,
                me = me,
                onChannel = { channelName = it },
                onAddChannel = { dialog = ChatDialog.CHANNEL },
                onInfo = { dialog = ChatDialog.INFO }
            )
        }
    }

    when (dialog) {
        ChatDialog.CREATE -> CreateDialog(
            onDismiss = { dialog = null },
            onCreated = { created ->
                selectedCode = created.code
                dialog = ChatDialog.INFO
            }
        )
        ChatDialog.JOIN -> JoinDialog(
            onDismiss = { dialog = null },
            onJoined = { joined ->
                selectedCode = joined.code
                dialog = null
            }
        )
        ChatDialog.CHANNEL -> if (room != null) {
            ChannelDialog(
                room = room,
                onDismiss = { dialog = null },
                onAdded = { added ->
                    channelName = added
                    dialog = null
                }
            )
        }
        ChatDialog.INFO -> if (room != null) {
            InfoDialog(
                room = room,
                onDismiss = { dialog = null },
                onLeft = {
                    selectedCode = null
                    dialog = null
                }
            )
        }
        null -> Unit
    }
}

@Composable
private fun LinkDot(link: ChatLink) {
    val color = when (link) {
        ChatLink.ON -> FpsGreen
        ChatLink.CONNECTING -> FpsYellow
        ChatLink.OFF -> FpsRed
    }
    val label = when (link) {
        ChatLink.ON -> stringResource(R.string.chat_link_on)
        ChatLink.CONNECTING -> stringResource(R.string.chat_link_connecting)
        ChatLink.OFF -> stringResource(R.string.chat_link_off)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun ChatEmpty(modifier: Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.chat_empty_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = stringResource(R.string.chat_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.chat_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ChatRoomView(
    modifier: Modifier,
    room: ChatRoom,
    channel: String,
    me: String,
    onChannel: (String) -> Unit,
    onAddChannel: () -> Unit,
    onInfo: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(room.channels, key = { it }) { name ->
                    FilterChip(
                        selected = name == channel,
                        onClick = { onChannel(name) },
                        label = { Text(text = "# $name", maxLines = 1) }
                    )
                }
            }
            TextButton(shape = PlagCorners.buttonShape, onClick = onAddChannel) { Text("+ #") }
            TextButton(shape = PlagCorners.buttonShape, onClick = onInfo) { Text(stringResource(R.string.chat_info_short)) }
        }

        val list = TokitoChat.messages[room.code].orEmpty().filter { it.channel == channel }
        val listState = rememberLazyListState()
        LaunchedEffect(list.size, channel, room.code) {
            if (list.isNotEmpty()) listState.scrollToItem(list.lastIndex)
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (list.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.chat_no_messages),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
            items(list, key = { it.id }) { message -> MessageBubble(message) }
        }

        Composer(roomCode = room.code, channel = channel, me = me)
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val cs = MaterialTheme.colorScheme
    val time = remember(message.time) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(message.time)) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(PlagCorners.of(14.dp)))
                .background(if (message.mine) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.7f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!message.mine) {
                Text(
                    text = message.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
            }
            val path = message.voicePath
            if (path != null) {
                val playing = TokitoChatVoice.playingId == message.id
                Row(
                    modifier = Modifier.clickable { TokitoChatVoice.toggle(path, message.id) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = if (playing) "■" else "▶", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "🎤 " + stringResource(R.string.chat_voice_seconds, (message.voiceMs + 500) / 1000),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Text(text = message.text, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                modifier = Modifier.align(Alignment.End),
                text = time,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Composer(roomCode: String, channel: String, me: String) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }
    val recording = TokitoChatVoice.recording
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        toast(context, if (granted) R.string.chat_hold_to_talk else R.string.chat_mic_denied)
    }
    val send: () -> Unit = {
        if (text.isNotBlank()) {
            if (TokitoChat.sendText(roomCode, channel, me, text)) text = "" else toast(context, R.string.chat_not_connected)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            modifier = Modifier.weight(1f),
            value = text,
            onValueChange = { text = it.take(400) },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.chat_input_hint, channel)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() })
        )
        //hold to record, let go to send
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (recording) FpsRed else cs.secondaryContainer)
                .pointerInput(roomCode, channel, me) {
                    detectTapGestures(onPress = {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            permission.launch(Manifest.permission.RECORD_AUDIO)
                        } else if (TokitoChatVoice.startRecording(context)) {
                            tryAwaitRelease()
                            val clip = TokitoChatVoice.stopRecording()
                            if (clip == null) {
                                toast(context, R.string.chat_voice_too_short)
                            } else if (!TokitoChat.sendVoice(roomCode, channel, me, clip.first, clip.second)) {
                                toast(context, R.string.chat_not_connected)
                            }
                        }
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            Text(text = "🎤", style = MaterialTheme.typography.titleMedium)
        }
        Button(shape = PlagCorners.buttonShape, onClick = send, enabled = text.isNotBlank()) { Text(stringResource(R.string.chat_send)) }
    }
}

@Composable
private fun CreateDialog(onDismiss: () -> Unit, onCreated: (ChatRoom) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    SimpleAlertDialog(
        title = stringResource(R.string.chat_create_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.chat_create_body), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.chat_name_hint)) }
                )
            }
        },
        confirmText = stringResource(R.string.chat_create),
        onConfirm = {
            val room = TokitoChat.createRoom(name)
            if (room == null) toast(context, R.string.chat_limit) else onCreated(room)
        },
        onCancel = onDismiss,
        onDismissRequest = onDismiss
    )
}

@Composable
private fun JoinDialog(onDismiss: () -> Unit, onJoined: (ChatRoom) -> Unit) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    SimpleAlertDialog(
        title = stringResource(R.string.chat_join_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().take(16)
                        invalid = false
                    },
                    singleLine = true,
                    isError = invalid,
                    label = { Text(stringResource(R.string.chat_join_code_hint)) }
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(24) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.chat_join_name_hint)) }
                )
                if (invalid) {
                    Text(
                        text = stringResource(R.string.chat_join_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmText = stringResource(R.string.chat_join),
        onConfirm = {
            if (TokitoChat.normalizeCode(code) == null) {
                invalid = true
            } else {
                val room = TokitoChat.joinRoom(code, label)
                if (room == null) toast(context, R.string.chat_limit) else onJoined(room)
            }
        },
        onCancel = onDismiss,
        onDismissRequest = onDismiss
    )
}

@Composable
private fun ChannelDialog(room: ChatRoom, onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    SimpleAlertDialog(
        title = stringResource(R.string.chat_channel_add),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(17)
                        invalid = false
                    },
                    singleLine = true,
                    isError = invalid,
                    label = { Text(stringResource(R.string.chat_channel_hint)) }
                )
                if (invalid) {
                    Text(
                        text = stringResource(R.string.chat_channel_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmText = stringResource(R.string.chat_channel_add),
        onConfirm = {
            val added = TokitoChat.addChannel(room.code, name)
            if (added == null) invalid = true else onAdded(added)
        },
        onCancel = onDismiss,
        onDismissRequest = onDismiss
    )
}

@Composable
private fun InfoDialog(room: ChatRoom, onDismiss: () -> Unit, onLeft: () -> Unit) {
    val context = LocalContext.current
    var confirmLeave by remember { mutableStateOf(false) }
    val pretty = TokitoChat.prettyCode(room.code)
    SimpleAlertDialog(
        title = stringResource(R.string.chat_info_title, room.label),
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = stringResource(R.string.chat_info_code), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = pretty,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(shape = PlagCorners.buttonShape, onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Plag chat", pretty))
                        toast(context, R.string.chat_copied)
                    }) { Text(stringResource(R.string.chat_copy)) }
                    TextButton(shape = PlagCorners.buttonShape, onClick = {
                        try {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, context.getString(R.string.chat_share_text, pretty))
                            }
                            context.startActivity(Intent.createChooser(share, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Throwable) {
                            //no app to share with: the code can still be copied
                        }
                    }) { Text(stringResource(R.string.chat_share)) }
                }
                Text(
                    text = stringResource(R.string.chat_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmText = stringResource(R.string.chat_close),
        dismissText = stringResource(if (confirmLeave) R.string.chat_leave_confirm else R.string.chat_leave),
        onConfirm = onDismiss,
        onCancel = {
            if (confirmLeave) {
                TokitoChat.leaveRoom(room.code)
                onLeft()
            } else {
                confirmLeave = true
            }
        },
        onDismissRequest = onDismiss
    )
}

private fun toast(context: Context, @StringRes res: Int) {
    Toast.makeText(context, res, Toast.LENGTH_SHORT).show()
}
