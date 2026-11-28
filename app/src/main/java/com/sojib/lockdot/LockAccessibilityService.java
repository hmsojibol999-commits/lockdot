package com.sojib.lockdot;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public class LockAccessibilityService extends AccessibilityService {
    private static final String PREFS = "devicepulse_position";
    private static final String SETTINGS_PREFS = "devicepulse_settings";
    private static final String KEY_FLOATING_ENABLED = "floating_enabled";
    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String ACTION_FLOATING_CHANGED =
            "com.sojib.lockdot.action.FLOATING_BUTTON_CHANGED";

    private WindowManager windowManager;
    private LockButton lockButton;
    private WindowManager.LayoutParams layoutParams;
    private float downRawX;
    private float downRawY;
    private int downWindowX;
    private int downWindowY;
    private boolean dragged;
    private int buttonSize;
    private boolean receiverRegistered;

    private final BroadcastReceiver controlReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            applyDesiredVisibility();
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        registerControlReceiver();
        applyDesiredVisibility();
    }

    private void registerControlReceiver() {
        if (receiverRegistered) return;
        IntentFilter filter = new IntentFilter(ACTION_FLOATING_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(controlReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(controlReceiver, filter);
            }
            receiverRegistered = true;
        } catch (RuntimeException ignored) {
            receiverRegistered = false;
        }
    }

    private void applyDesiredVisibility() {
        boolean shouldShow = getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE)
                .getBoolean(KEY_FLOATING_ENABLED, false);
        if (shouldShow) showFloatingButton();
        else removeFloatingButton();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Deliberately do not inspect event text, window content, or app UI.
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }

    @Override
    public boolean onUnbind(Intent intent) {
        removeFloatingButton();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        removeFloatingButton();
        if (receiverRegistered) {
            try {
                unregisterReceiver(controlReceiver);
            } catch (RuntimeException ignored) {
                // Receiver may already have been removed by the system.
            }
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    private void showFloatingButton() {
        if (lockButton != null) return;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) return;

        buttonSize = dp(52);
        lockButton = new LockButton();
        lockButton.setContentDescription("Lock screen");
        lockButton.setOnClickListener(view -> lockScreen());
        lockButton.setOnTouchListener(this::handleTouch);

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int defaultX = Math.max(dp(8), screenWidth - buttonSize - dp(14));
        int defaultY = Math.max(dp(120), screenHeight / 3);
        int savedX = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_X, defaultX);
        int savedY = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_Y, defaultY);

        layoutParams = new WindowManager.LayoutParams(
                buttonSize,
                buttonSize,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        layoutParams.gravity = Gravity.TOP | Gravity.LEFT;
        layoutParams.x = clamp(savedX, 0, Math.max(0, screenWidth - buttonSize));
        layoutParams.y = clamp(savedY, 0, Math.max(0, screenHeight - buttonSize));

        try {
            windowManager.addView(lockButton, layoutParams);
        } catch (RuntimeException exception) {
            lockButton = null;
            layoutParams = null;
            Toast.makeText(this, "DevicePulse could not show its floating button.", Toast.LENGTH_LONG).show();
        }
    }

    private boolean handleTouch(View view, MotionEvent event) {
        if (layoutParams == null || windowManager == null) return false;

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                downWindowX = layoutParams.x;
                downWindowY = layoutParams.y;
                dragged = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                int dx = Math.round(event.getRawX() - downRawX);
                int dy = Math.round(event.getRawY() - downRawY);
                if (!dragged && (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5))) {
                    dragged = true;
                }
                if (dragged) {
                    int screenWidth = getResources().getDisplayMetrics().widthPixels;
                    int screenHeight = getResources().getDisplayMetrics().heightPixels;
                    layoutParams.x = clamp(downWindowX + dx, 0, Math.max(0, screenWidth - buttonSize));
                    layoutParams.y = clamp(downWindowY + dy, 0, Math.max(0, screenHeight - buttonSize));
                    try {
                        windowManager.updateViewLayout(lockButton, layoutParams);
                    } catch (RuntimeException ignored) {
                        // The system may remove the overlay while changing display state.
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
                if (dragged) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putInt(KEY_X, layoutParams.x)
                            .putInt(KEY_Y, layoutParams.y)
                            .apply();
                } else {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    view.performClick();
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                return true;

            default:
                return false;
        }
    }

    private void lockScreen() {
        boolean success = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        if (!success) {
            Toast.makeText(this, "Android could not lock the screen. Try again.", Toast.LENGTH_SHORT).show();
        }
    }

    private void removeFloatingButton() {
        if (windowManager != null && lockButton != null) {
            try {
                windowManager.removeView(lockButton);
            } catch (RuntimeException ignored) {
                // Already removed by the system.
            }
        }
        lockButton = null;
        layoutParams = null;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    private final class LockButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path shackle = new Path();

        LockButton() {
            super(LockAccessibilityService.this);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(238, 54, 214, 160));
            canvas.drawCircle(cx, cy, Math.min(w, h) * 0.48f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.2f));
            paint.setColor(Color.argb(150, 255, 255, 255));
            canvas.drawCircle(cx, cy, Math.min(w, h) * 0.46f, paint);

            float bodyW = dp(21);
            float bodyH = dp(16);
            float bodyTop = cy - dp(1);
            rect.set(cx - bodyW / 2f, bodyTop, cx + bodyW / 2f, bodyTop + bodyH);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(11, 17, 23));
            canvas.drawRoundRect(rect, dp(3), dp(3), paint);

            shackle.reset();
            shackle.moveTo(cx - dp(7), bodyTop + dp(2));
            shackle.lineTo(cx - dp(7), bodyTop - dp(4));
            shackle.cubicTo(cx - dp(7), bodyTop - dp(13),
                    cx + dp(7), bodyTop - dp(13),
                    cx + dp(7), bodyTop - dp(4));
            shackle.lineTo(cx + dp(7), bodyTop + dp(2));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(shackle, paint);
        }
    }
}
