package com.suirei.shellgpt.terminal;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/** Minimal ShellGPT-owned replacement for Termux's CPU wake-lock service. */
public final class ShellGptWakeLockService extends Service {
    public static final String ACTION_WAKE_LOCK = "com.suirei.shellgpt.action.WAKE_LOCK";
    public static final String ACTION_WAKE_UNLOCK = "com.suirei.shellgpt.action.WAKE_UNLOCK";
    private static final String TAG = "ShellGPT-WakeLock";
    private static final long MAX_LOCK_MILLIS = 12L * 60L * 60L * 1000L;

    private PowerManager.WakeLock wakeLock;

    @Override
    public void onCreate() {
        super.onCreate();
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShellGPT:Terminal");
            wakeLock.setReferenceCounted(false);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_WAKE_LOCK.equals(action)) {
            if (wakeLock == null) {
                Log.e(TAG, "PowerManager is unavailable; wake lock was not acquired");
            } else if (!wakeLock.isHeld()) {
                wakeLock.acquire(MAX_LOCK_MILLIS);
                Log.i(TAG, "CPU wake lock acquired (12-hour safety timeout)");
            }
        } else if (ACTION_WAKE_UNLOCK.equals(action)) {
            releaseWakeLock();
            stopSelfResult(startId);
        } else {
            Log.w(TAG, "Ignoring unsupported service action: " + action);
            stopSelfResult(startId);
        }
        return START_NOT_STICKY;
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
            Log.i(TAG, "CPU wake lock released");
        }
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
