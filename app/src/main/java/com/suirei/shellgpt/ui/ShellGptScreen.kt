package com.suirei.shellgpt.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.suirei.shellgpt.ShellGptViewModel
import com.suirei.shellgpt.ui.TranscriptRole
import com.termux.view.TerminalView

private val Bg = Color(0xFF0D1117)
private val Header = Color(0xFF17212B)
private val UserBubble = Color(0xFF174B3C)
private val AiBubble = Color(0xFF202C37)
private val Green = Color(0xFF50D890)
private val Blue = Color(0xFF7CC8FF)
private val TextMain = Color(0xFFE4EDF4)
private val Muted = Color(0xFF91A4B5)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShellGptScreen(vm: ShellGptViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf("") }
    var modelMenu by remember { mutableStateOf(false) }
    var terminalSelected by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? Activity

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text, terminalSelected) {
        if (!terminalSelected && state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier.fillMaxWidth().background(Header).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Terminal, null, tint = Green)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("ShellGPT", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(state.status, color = Muted, fontSize = 10.sp, maxLines = 1)
            }
            if (state.connected) {
                Text("CONNECTED", color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("OFFLINE", color = Color(0xFFFFC66D), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            Modifier.fillMaxWidth().background(Color(0xFF111A22)).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                state.accountLabel.ifBlank { "ChatGPT account belum terhubung" },
                color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1
            )
            if (!state.connected) {
                TextButton(
                    enabled = !state.busy && activity != null,
                    onClick = { activity?.let(vm::signIn) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) { Text("Connect", color = Green, fontSize = 11.sp) }
            } else {
                TextButton(
                    enabled = !state.busy,
                    onClick = vm::signOutLocal,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) { Text("Sign out", color = Color(0xFFFF9A8B), fontSize = 11.sp) }
            }
        }

        Row(
            Modifier.fillMaxWidth().background(Header).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MODEL", color = Muted, fontSize = 9.sp)
            Spacer(Modifier.width(8.dp))
            Box {
                TextButton(
                    enabled = state.models.isNotEmpty(),
                    onClick = { modelMenu = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        state.models.firstOrNull { it.slug == state.selectedModel }?.displayName ?: "Belum dipilih",
                        color = Blue, fontSize = 11.sp
                    )
                }
                DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                    state.models.forEach { model ->
                        DropdownMenuItem(
                            text = { Text(model.displayName) },
                            onClick = { vm.selectModel(model.slug); modelMenu = false }
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                enabled = state.connected && !state.busy,
                onClick = vm::loadModels,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Refresh", color = Muted, fontSize = 10.sp) }
        }

        Row(
            Modifier.fillMaxWidth().background(Bg).padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !terminalSelected,
                onClick = { terminalSelected = false },
                label = { Text("ChatGPT") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF174B3C))
            )
            FilterChip(
                selected = terminalSelected,
                onClick = { terminalSelected = true },
                label = { Text("Terminal") },
                leadingIcon = { Icon(Icons.Default.Terminal, null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF174B3C))
            )
        }

        if (terminalSelected) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                if (state.termuxReady) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize().background(Color(0xFF0D1117), RoundedCornerShape(10.dp)),
                        factory = { ctx ->
                            TerminalView(ctx, null).also { view ->
                                view.setPadding(8, 8, 8, 8)
                                vm.terminalController.attach(view)
                            }
                        },
                        update = { view -> vm.terminalController.attach(view) },
                        onRelease = { view -> vm.terminalController.detach(view) }
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(Color(0xFF0D1117), RoundedCornerShape(10.dp)).padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(state.termuxStatus, color = Muted, fontSize = 13.sp)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(Header).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text("AI-CONTROLLED · SATU SESI · SATU PTY", color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text("ChatGPT menjalankan perintah pada terminal ini. Keyboard manual dinonaktifkan; sesi PTY tetap persisten.", color = Muted, fontSize = 10.sp)
                Text(if (state.termuxReady) "TERMUX BOOTSTRAP · \\$PREFIX · AARCH64" else "TERMUX ENVIRONMENT INITIALIZING", color = Muted, fontSize = 9.sp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.messages, key = { it.id }) { item -> TranscriptBubble(item) }
                if (state.busy) item { Text("  ...", color = Green, fontSize = 13.sp) }
            }

            Column(Modifier.fillMaxWidth().background(Header).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.weight(1f), color = Color(0xFF263744), shape = RoundedCornerShape(12.dp)) {
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Green),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { vm.sendMessage(draft); draft = "" }),
                            decorationBox = { inner ->
                                Box {
                                    if (draft.isEmpty()) Text("Ketik pesan...", color = Muted, fontSize = 14.sp)
                                    inner()
                                }
                            }
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        enabled = draft.isNotBlank() && !state.busy,
                        onClick = { vm.sendMessage(draft); draft = "" },
                        modifier = Modifier.background(
                            if (draft.isNotBlank() && !state.busy) Color(0xFF176B50) else Color(0xFF263744),
                            RoundedCornerShape(12.dp)
                        )
                    ) { Icon(Icons.Default.ArrowUpward, "Kirim", tint = Color.White) }
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("SHELLGPT CHAT", color = Muted, fontSize = 9.sp)
                    Text("TERMINAL: 1 SESI PERSISTEN", color = Muted, fontSize = 9.sp)
                }
            }
        }
    }
}

/**
 * Small, dependency-free Markdown renderer for chat messages.
 * Supports headings, unordered/ordered list markers, bold, italic, inline code,
 * and fenced code blocks. Unsupported Markdown remains readable as plain text.
 */
@Composable
private fun MarkdownText(markdown: String) {
    val annotated = remember(markdown) {
        buildAnnotatedString {
            val lines = markdown.replace("\r\n", "\n").split('\n')
            var inCode = false
            for ((index, rawLine) in lines.withIndex()) {
                val line = rawLine
                if (line.trimStart().startsWith("```")) {
                    inCode = !inCode
                    if (index != lines.lastIndex) append("\n")
                    continue
                }
                if (inCode) {
                    withStyle(SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = Color(0xFF111A22),
                        color = Color(0xFFB8E6CB)
                    )) { append(line) }
                } else {
                    val heading = Regex("^(#{1,3})\\s+").find(line)
                    val content = if (heading != null) line.substring(heading.value.length) else line
                    val prefix = when {
                        content.startsWith("- ") || content.startsWith("* ") -> "• "
                        Regex("^\\d+\\.\\s").containsMatchIn(content) -> {
                            val match = Regex("^(\\d+)\\.\\s").find(content)
                            "${match?.groupValues?.get(1) ?: "1"}. "
                        }
                        else -> ""
                    }
                    val body = when {
                        content.startsWith("- ") || content.startsWith("* ") -> content.drop(2)
                        Regex("^\\d+\\.\\s").containsMatchIn(content) -> content.replaceFirst(Regex("^\\d+\\.\\s"), "")
                        else -> content
                    }
                    if (prefix.isNotEmpty()) append(prefix)
                    if (heading != null) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = TextMain)) {
                            appendInlineMarkdown(body)
                        }
                    } else {
                        appendInlineMarkdown(body)
                    }
                }
                if (index != lines.lastIndex) append("\n")
            }
        }
    }
    Text(
        annotated,
        color = TextMain,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInlineMarkdown(source: String) {
    val token = Regex("(\\*\\*.+?\\*\\*)|(\\*[^*]+\\*)|(`[^`]+`)")
    var cursor = 0
    token.findAll(source).forEach { match ->
        append(source.substring(cursor, match.range.first))
        val value = match.value
        when {
            value.startsWith("**") && value.endsWith("**") -> withStyle(
                SpanStyle(fontWeight = FontWeight.Bold)
            ) { append(value.substring(2, value.length - 2)) }
            value.startsWith("*") && value.endsWith("*") -> withStyle(
                SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            ) { append(value.substring(1, value.length - 1)) }
            value.startsWith("`") && value.endsWith("`") -> withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    background = Color(0xFF111A22),
                    color = Color(0xFFB8E6CB)
                )
            ) { append(value.substring(1, value.length - 1)) }
        }
        cursor = match.range.last + 1
    }
    if (cursor < source.length) append(source.substring(cursor))
}

@Composable
private fun TranscriptBubble(item: TranscriptItem) {
    val user = item.role == TranscriptRole.USER
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.fillMaxWidth(if (user) 0.86f else 0.94f)
                .background(if (user) UserBubble else AiBubble, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            if (!user) {
                Text("CHATGPT", color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
            }
            MarkdownText(item.text)
            item.output?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Green, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 12.sp, lineHeight = 18.sp)
            }
            if (user) {
                Spacer(Modifier.height(5.dp))
                Text("You", color = Color(0xFFA5D6C2), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}
