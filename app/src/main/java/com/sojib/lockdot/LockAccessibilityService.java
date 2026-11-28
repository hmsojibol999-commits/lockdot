package com.sojib.lockdot;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;

public class LockAccessibilityService extends AccessibilityService {
    private static volatile LockAccessibilityService activeService;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        activeService = this;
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
    public boolean onUnbind(android.content.Intent intent) {
        if (activeService == this) activeService = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (activeService == this) activeService = null;
        super.onDestroy();
    }

    public static boolean isEnabled(Context context) {
        String enabledServices = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabledServices)) return false;

        ComponentName expected = new ComponentName(context, LockAccessibilityService.class);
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

    public static boolean lockNow() {
        LockAccessibilityService service = activeService;
        return service != null && service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }
}
