# Terminal button force-close fix

## Logcat diagnosis

The crash was:

`NullPointerException: Attempt to read ... TerminalRenderer.mFontWidth on a null object reference`

at `TerminalView.updateSize()` called by `TerminalView.onSizeChanged()` during Compose `AndroidView` layout.

The vendored Termux `TerminalView` constructor does not create `mRenderer`. The host app must initialize the renderer by calling `setTextSize()` before attaching a session or allowing a measured view to update its size.

## Fix

`TermuxTerminalController.attach()` now calls:

`if (view.mRenderer == null) view.setTextSize(14);`

before setting the client and calling `attachSession()`.

This initializes the renderer while no session is attached, so the internal `updateSize()` safely returns. Then `attachSession()` can calculate rows/columns with a valid renderer.

No JNI, PTY, native library, shell command, or single-session ownership code was changed.
