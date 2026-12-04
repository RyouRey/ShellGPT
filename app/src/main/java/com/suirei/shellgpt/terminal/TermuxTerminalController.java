package com.suirei.shellgpt.terminal;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.os.Handler;
import android.os.Looper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import android.view.KeyEvent;
import android.view.MotionEvent;

import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

/** ShellGPT host adapter for vendored Termux libraries. Owns exactly one persistent PTY. */
public final class TermuxTerminalController {
    private final Context appContext;
    private final TermuxEnvironmentManager termuxEnvironment;
    private TerminalSession terminalSession;
    private TerminalView attachedView;
    private boolean commandRunning;
    private Runnable activeCommandPoll;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface CommandCallback { void onComplete(String output, int exitCode); void onError(String message); }

    private final TerminalSessionClient sessionClient = new TerminalSessionClient() {
        @Override public void onTextChanged(TerminalSession session) { refresh(); }
        @Override public void onTitleChanged(TerminalSession session) { refresh(); }
        @Override public void onSessionFinished(TerminalSession session) {
            synchronized (TermuxTerminalController.this) { commandRunning = false; }
            refresh();
        }
        @Override public void onCopyTextToClipboard(TerminalSession session, String text) {
            ClipboardManager clipboard = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("ShellGPT terminal", text));
        }
        @Override public void onPasteTextFromClipboard(TerminalSession session) {
            ClipboardManager clipboard = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || clipboard.getPrimaryClip() == null || clipboard.getPrimaryClip().getItemCount() == 0) return;
            CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(appContext);
            if (attachedView != null && attachedView.mEmulator != null && text != null) attachedView.mEmulator.paste(text.toString());
        }
        @Override public void onBell(TerminalSession session) { }
        @Override public void onColorsChanged(TerminalSession session) { refresh(); }
        @Override public void onTerminalCursorStateChange(boolean state) {
            if (attachedView != null) attachedView.setTerminalCursorBlinkerState(state, false);
        }
        @Override public Integer getTerminalCursorStyle() { return null; }
        @Override public void logError(String tag, String message) { Log.e(tag, message); }
        @Override public void logWarn(String tag, String message) { Log.w(tag, message); }
        @Override public void logInfo(String tag, String message) { Log.i(tag, message); }
        @Override public void logDebug(String tag, String message) { Log.d(tag, message); }
        @Override public void logVerbose(String tag, String message) { Log.v(tag, message); }
        @Override public void logStackTraceWithMessage(String tag, String message, Exception e) { Log.e(tag, message, e); }
        @Override public void logStackTrace(String tag, Exception e) { Log.e(tag, "Terminal exception", e); }
    };

    private final TerminalViewClient viewClient = new TerminalViewClient() {
        @Override public float onScale(float scale) { return Math.max(0.65f, Math.min(1.8f, scale)); }
        @Override public void onSingleTapUp(MotionEvent event) { /* display-only terminal: no manual keyboard input */ }
        @Override public boolean shouldBackButtonBeMappedToEscape() { return false; }
        @Override public boolean shouldEnforceCharBasedInput() { return true; }
        @Override public boolean shouldUseCtrlSpaceWorkaround() { return false; }
        @Override public boolean isTerminalViewSelected() { return true; }
        @Override public void copyModeChanged(boolean copyMode) { }
        @Override public boolean onKeyDown(int keyCode, KeyEvent event, TerminalSession session) { return false; }
        @Override public boolean onKeyUp(int keyCode, KeyEvent event) { return false; }
        @Override public boolean onLongPress(MotionEvent event) { return false; }
        @Override public boolean readControlKey() { return false; }
        @Override public boolean readAltKey() { return false; }
        @Override public boolean readShiftKey() { return false; }
        @Override public boolean readFnKey() { return false; }
        @Override public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession session) { return false; }
        @Override public void onEmulatorSet() { if (attachedView != null) attachedView.setTerminalCursorBlinkerState(true, true); }
        @Override public void logError(String tag, String message) { Log.e(tag, message); }
        @Override public void logWarn(String tag, String message) { Log.w(tag, message); }
        @Override public void logInfo(String tag, String message) { Log.i(tag, message); }
        @Override public void logDebug(String tag, String message) { Log.d(tag, message); }
        @Override public void logVerbose(String tag, String message) { Log.v(tag, message); }
        @Override public void logStackTraceWithMessage(String tag, String message, Exception e) { Log.e(tag, message, e); }
        @Override public void logStackTrace(String tag, Exception e) { Log.e(tag, "Terminal view exception", e); }
    };

    public TermuxTerminalController(Context context, TermuxEnvironmentManager environment) {
        appContext = context.getApplicationContext();
        termuxEnvironment = environment;
    }

    public void attach(TerminalView view) {
        attachedView = view;
        // Termux TerminalView does not initialize mRenderer in its constructor.
        // Initialize it before attaching a session: attachSession() can call updateSize()
        // immediately when Compose has already measured the AndroidView. Without this,
        // updateSize() dereferences a null mRenderer and crashes during the first layout.
        if (view.mRenderer == null) view.setTextSize(14);

        view.setTerminalViewClient(viewClient);
        // Terminal is an AI-controlled display, not a manual input surface.
        // Keep it non-focusable so Android never opens the soft keyboard.
        view.setFocusable(false);
        view.setFocusableInTouchMode(false);
        view.setBackgroundColor(Color.rgb(13, 17, 23));
        if (terminalSession == null && termuxEnvironment.isInstalled()) terminalSession = createSession();
        if (terminalSession != null) view.attachSession(terminalSession);
        view.setTerminalCursorBlinkerRate(500);
        view.setTerminalCursorBlinkerState(true, true);
    }

    /**
     * Execute a model-issued command in the one persistent PTY and capture its output.
     * A unique completion marker avoids confusing normal command output with completion.
     */
    public void executeCommand(String command, CommandCallback callback) {
        if (command == null || command.trim().isEmpty()) {
            callback.onError("Perintah kosong");
            return;
        }

        synchronized (this) {
            if (commandRunning) {
                callback.onError("Perintah sebelumnya masih berjalan di PTY yang sama. Tunggu sampai selesai agar output tidak tercampur.");
                return;
            }
            if (terminalSession == null) {
                if (!termuxEnvironment.isInstalled()) {
                    callback.onError("Lingkungan Termux belum terpasang. Selesaikan instalasi bootstrap terlebih dahulu.");
                    return;
                }
                terminalSession = createSession();
                terminalSession.updateSize(80, 24, 8, 16);
                if (attachedView != null) attachedView.attachSession(terminalSession);
            }
            if (!terminalSession.isRunning()) {
                callback.onError("Sesi terminal sudah berhenti");
                return;
            }
            commandRunning = true;
        }

        final String marker = "__SHELLGPT_DONE_" + UUID.randomUUID().toString().replace("-", "") + "__";
        final String before = currentTranscript();
        final String script = "{\n" + command + "\n}; __sg_status=$?; printf '\\n" + marker + ":%s\\n' \"$__sg_status\"\n";
        final byte[] scriptBytes = script.getBytes(StandardCharsets.UTF_8);
        try {
            terminalSession.write(scriptBytes, 0, scriptBytes.length);
        } catch (Exception e) {
            synchronized (this) { commandRunning = false; }
            callback.onError("Gagal mengirim perintah ke PTY: " + e.getMessage());
            return;
        }

        final long deadline = android.os.SystemClock.uptimeMillis() + 120000L;
        final Runnable poll = new Runnable() {
            private boolean callbackDelivered;

            private void releaseQueue() {
                synchronized (TermuxTerminalController.this) {
                    commandRunning = false;
                    if (activeCommandPoll == this) activeCommandPoll = null;
                }
            }

            @Override public void run() {
                String transcript = currentTranscript();
                int at = transcript.lastIndexOf(marker + ":");
                if (at >= 0) {
                    String statusText = transcript.substring(at + marker.length() + 1).split("\\n", 2)[0].trim();
                    int status;
                    try { status = Integer.parseInt(statusText); } catch (Exception e) { status = -1; }
                    String output = transcript.startsWith(before)
                        ? transcript.substring(before.length(), at)
                        : transcript.substring(Math.max(0, at - 12000), at);
                    output = output.replaceFirst("^\\s*\\n", "").trim();
                    releaseQueue();
                    if (!callbackDelivered) callback.onComplete(output, status);
                } else if (terminalSession == null || !terminalSession.isRunning()) {
                    releaseQueue();
                    if (!callbackDelivered) callback.onError("Sesi terminal berhenti sebelum completion marker diterima");
                } else {
                    if (!callbackDelivered && android.os.SystemClock.uptimeMillis() >= deadline) {
                        callbackDelivered = true;
                        callback.onError("Timeout 120 detik: perintah masih berjalan. Perintah baru ditahan sampai proses lama selesai agar output PTY tidak tercampur.");
                    }
                    // Keep watching after reporting timeout. Release the PTY only when
                    // the original command actually finishes or the session stops.
                    mainHandler.postDelayed(this, callbackDelivered ? 1000 : 100);
                }
            }
        };
        synchronized (this) { activeCommandPoll = poll; }
        mainHandler.postDelayed(poll, 100);
    }

    private String currentTranscript() {
        if (terminalSession == null || terminalSession.getEmulator() == null) return "";
        return terminalSession.getEmulator().getScreen().getTranscriptText();
    }

    private TerminalSession createSession() {
        String home = termuxEnvironment.getHome().getAbsolutePath();
        String shell = termuxEnvironment.getLoginShell();
        return new TerminalSession(shell, home,
            new String[]{shell, "--login", "-i"},
            termuxEnvironment.buildEnvironment(), 2000, sessionClient);
    }

    public void detach(TerminalView view) { if (attachedView == view) attachedView = null; }

    public void close() {
        synchronized (this) {
            attachedView = null;
            if (activeCommandPoll != null) {
                mainHandler.removeCallbacks(activeCommandPoll);
                activeCommandPoll = null;
            }
            commandRunning = false;
            if (terminalSession != null) {
                terminalSession.finishIfRunning();
                terminalSession = null;
            }
        }
    }

    private void refresh() { if (attachedView != null) attachedView.onScreenUpdated(); }
}
