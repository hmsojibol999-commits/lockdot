package com.sojib.lockdot;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Toast;

public class DevicePulseWidgetClickReceiver extends BroadcastReceiver {
    public static final String ACTION_LOCK =
            "com.sojib.lockdot.action.HOME_WIDGET_LOCK";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_LOCK.equals(intent.getAction())) return;
        if (!isAccessibilityServiceEnabled(context)) {
            Toast.makeText(context,
                    "Open DevicePulse and enable its Accessibility service first.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        LockAccessibilityService.requestLock(context);
    }

    private boolean isAccessibilityServiceEnabled(Context context) {
        String enabledServices = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabledServices)) return false;

        ComponentName expected = new ComponentName(
                context, LockAccessibilityService.class);
        String expectedFull = expected.flattenToString();
        String expectedShort = expected.flattenToShortString();
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabledServices);
        while (splitter.hasNext()) {
            String entry = splitter.next();
            if (expectedFull.equalsIgnoreCase(entry)
                    || expectedShort.equalsIgnoreCase(entry)) return true;
            ComponentName parsed = ComponentName.unflattenFromString(entry);
            if (expected.equals(parsed)) return true;
        }
        return false;
    }
}
