package com.sojib.lockdot;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public class LockAccessibilityService extends AccessibilityService {
    public static final String ACTION_WIDGET_LOCK =
            "com.sojib.lockdot.action.WIDGET_LOCK";

    private boolean receiverRegistered;

    private final BroadcastReceiver lockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ACTION_WIDGET_LOCK.equals(intent.getAction())) {
                lockScreen();
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (receiverRegistered) return;

        IntentFilter filter = new IntentFilter(ACTION_WIDGET_LOCK);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(lockReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(lockReceiver, filter);
            }
            receiverRegistered = true;
        } catch (RuntimeException exception) {
            receiverRegistered = false;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally do not inspect event content, text, or app windows.
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }

    @Override
    public void onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(lockReceiver);
            } catch (RuntimeException ignored) {
                // The receiver may already have been unregistered.
            }
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    public static void requestLock(Context context) {
        Intent intent = new Intent(ACTION_WIDGET_LOCK);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    private void lockScreen() {
        boolean success = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        if (!success) {
            Toast.makeText(this,
                    "Android could not lock the screen. Check Accessibility setup and try again.",
                    Toast.LENGTH_SHORT).show();
        }
    }
}
