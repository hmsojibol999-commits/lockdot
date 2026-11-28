package com.sojib.lockdot;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

public class LockShortcutActivity extends Activity {
    public static final String ACTION_LOCK_SCREEN =
            "com.sojib.lockdot.action.LOCK_SCREEN_SHORTCUT";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!ACTION_LOCK_SCREEN.equals(getIntent().getAction())) {
            finish();
            return;
        }

        if (!LockAccessibilityService.isEnabled(this)) {
            Toast.makeText(this,
                    "Enable DevicePulse Accessibility in Settings first.",
                    Toast.LENGTH_LONG).show();
        } else if (!LockAccessibilityService.homeThenLock()) {
            Toast.makeText(this,
                    "DevicePulse Accessibility is not active. Open DevicePulse and enable it again.",
                    Toast.LENGTH_LONG).show();
        }

        // The service has already sent HOME and scheduled the lock action.
        finish();
    }
}
