package com.sojib.lockdot;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(11, 17, 23);
    private static final int CARD = Color.rgb(20, 29, 38);
    private static final int MUTED = Color.rgb(151, 166, 180);
    private static final int TEXT = Color.rgb(240, 245, 248);
    private static final int ACCENT = Color.rgb(54, 214, 160);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean resumed;
    private long previousRx = -1L;
    private long previousTx = -1L;
    private long previousNetworkTime = -1L;
    private long lastSlowRefresh = 0L;

    private TextView lockStatus;
    private Button lockControl;
    private TextView networkType;
    private TextView downloadSpeed;
    private TextView uploadSpeed;
    private TextView totalDownload;
    private TextView totalUpload;
    private TextView batteryState;
    private TextView batteryMode;
    private TextView batteryPower;
    private TextView batteryCurrent;
    private TextView batteryVoltage;
    private TextView batteryTemperature;
    private TextView batteryEta;
    private TextView batteryHealth;
    private TextView chargerMax;
    private TextView socValue;
    private TextView coreValue;
    private TextView frequencyValue;
    private TextView cpuLoadValue;
    private TextView gpuValue;
    private TextView gpuLoadValue;
    private TextView ramValue;
    private TextView storageValue;
    private TextView displayValue;
    private TextView thermalValue;

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            refreshDashboard();
            handler.postDelayed(this, 1_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        setContentView(buildScreen());
        loadGpuInfo();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        refreshLockControl();
        refreshDashboard();
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, 1_000L);
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(refreshRunnable);
        previousRx = -1L;
        previousTx = -1L;
        previousNetworkTime = -1L;
        super.onPause();
    }

    private View buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(28));
        root.setClipToPadding(false);
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("DevicePulse");
        title.setTextColor(TEXT);
        title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Simple device monitor");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(13);
        LinearLayout.LayoutParams subParams = params(-1, -2);
        subParams.topMargin = dp(3);
        root.addView(subtitle, subParams);

        LinearLayout lockCard = createCard();
        LinearLayout.LayoutParams lockCardParams = params(-1, -2);
        lockCardParams.topMargin = dp(18);
        root.addView(lockCard, lockCardParams);

        TextView lockHeading = heading("HOME SCREEN LOCK SHORTCUT");
        lockCard.addView(lockHeading);
        lockStatus = new TextView(this);
        lockStatus.setTextColor(TEXT);
        lockStatus.setTextSize(14);
        LinearLayout.LayoutParams lockStatusParams = params(-1, -2);
        lockStatusParams.topMargin = dp(8);
        lockCard.addView(lockStatus, lockStatusParams);

        lockControl = new Button(this);
        lockControl.setText("ADD LOCK ICON TO HOME SCREEN");
        lockControl.setAllCaps(false);
        lockControl.setTextColor(BG);
        lockControl.setTextSize(14);
        lockControl.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        lockControl.setMinHeight(dp(48));
        lockControl.setBackground(roundRect(ACCENT, dp(12)));
        lockControl.setOnClickListener(view -> addHomeScreenShortcut());
        LinearLayout.LayoutParams controlParams = params(-1, dp(50));
        controlParams.topMargin = dp(12);
        lockCard.addView(lockControl, controlParams);

        TextView lockHint = smallText("Enable Accessibility once, then tap Add Lock Icon. Confirm the launcher prompt to place a Lock icon on your Home Screen. Drag it beside Camera or any other app. It does not float over apps.");
        LinearLayout.LayoutParams hintParams = params(-1, -2);
        hintParams.topMargin = dp(8);
        lockCard.addView(lockHint, hintParams);

        LinearLayout networkCard = createCard();
        addCardTo(root, networkCard, "NETWORK");
        networkType = addRow(networkCard, "Connection", "Checking...");
        downloadSpeed = addRow(networkCard, "↓ Download speed", "0 Mbps");
        uploadSpeed = addRow(networkCard, "↑ Upload speed", "0 Mbps");
        totalDownload = addRow(networkCard, "Downloaded since boot", "Checking...");
        totalUpload = addRow(networkCard, "Uploaded since boot", "Checking...");

        LinearLayout batteryCard = createCard();
        addCardTo(root, batteryCard, "BATTERY & CHARGING");
        batteryState = addRow(batteryCard, "Battery", "Checking...");
        batteryMode = addRow(batteryCard, "Charging type", "Checking...");
        batteryPower = addRow(batteryCard, "Battery power (estimate)", "Checking...");
        batteryCurrent = addRow(batteryCard, "Current", "Checking...");
        batteryVoltage = addRow(batteryCard, "Voltage", "Checking...");
        batteryTemperature = addRow(batteryCard, "Temperature", "Checking...");
        batteryEta = addRow(batteryCard, "Time to full", "Checking...");
        chargerMax = addRow(batteryCard, "Charger capability", "Not reported");
        batteryHealth = addRow(batteryCard, "Battery health", "Checking...");
        TextView chargingNote = smallText("Turbo / Quick Charge is shown only when the phone exposes a charger type. Wattage is an estimate at the battery, not the charger's rated output.");
        LinearLayout.LayoutParams chargingNoteParams = params(-1, -2);
        chargingNoteParams.topMargin = dp(8);
        batteryCard.addView(chargingNote, chargingNoteParams);

        LinearLayout hardwareCard = createCard();
        addCardTo(root, hardwareCard, "HARDWARE");
        socValue = addRow(hardwareCard, "Processor", "Checking...");
        coreValue = addRow(hardwareCard, "CPU cores", "Checking...");
        frequencyValue = addRow(hardwareCard, "CPU frequency", "Checking...");
        cpuLoadValue = addRow(hardwareCard, "CPU load", "Checking...");
        gpuValue = addRow(hardwareCard, "GPU", "Reading graphics driver...");
        gpuLoadValue = addRow(hardwareCard, "GPU load", "Not exposed by standard Android");
        ramValue = addRow(hardwareCard, "RAM (OS-visible)", "Checking...");
        storageValue = addRow(hardwareCard, "Internal storage", "Checking...");
        displayValue = addRow(hardwareCard, "Display", "Checking...");
        thermalValue = addRow(hardwareCard, "System thermal status", "Checking...");
        TextView hardwareNote = smallText("Some CPU frequency, CPU load, or thermal readings may be hidden by the phone firmware. GPU load is normally restricted for non-root apps.");
        LinearLayout.LayoutParams hardwareNoteParams = params(-1, -2);
        hardwareNoteParams.topMargin = dp(8);
        hardwareCard.addView(hardwareNote, hardwareNoteParams);

        TextView footer = smallText("Local monitoring · No account · No ads · No Internet access");
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = params(-1, -2);
        footerParams.topMargin = dp(20);
        root.addView(footer, footerParams);

        return scroll;
    }

    private void addCardTo(LinearLayout root, LinearLayout card, String title) {
        LinearLayout.LayoutParams cardParams = params(-1, -2);
        cardParams.topMargin = dp(12);
        root.addView(card, cardParams);
        card.addView(heading(title));
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(roundRect(CARD, dp(16)));
        return card;
    }

    private TextView heading(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(ACCENT);
        view.setTextSize(11);
        view.setLetterSpacing(0.08f);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private TextView smallText(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(MUTED);
        view.setTextSize(11);
        view.setLineSpacing(dp(2), 1.0f);
        return view;
    }

    private TextView addRow(LinearLayout parent, String label, String initialValue) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView left = new TextView(this);
        left.setText(label);
        left.setTextColor(MUTED);
        left.setTextSize(12);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 0.9f));

        TextView right = new TextView(this);
        right.setText(initialValue);
        right.setTextColor(TEXT);
        right.setTextSize(12);
        right.setGravity(Gravity.END);
        right.setMaxWidth(dp(230));
        right.setTextIsSelectable(true);
        row.addView(right, new LinearLayout.LayoutParams(0, -2, 1.1f));

        parent.addView(row, params(-1, -2));
        View line = new View(this);
        line.setBackgroundColor(Color.rgb(37, 49, 61));
        parent.addView(line, params(-1, dp(1)));
        return right;
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception exception) {
            if (lockStatus != null) {
                lockStatus.setText("Open Settings, then Accessibility, and enable DevicePulse.");
            }
        }
    }

    private void refreshLockControl() {
        if (lockControl == null || lockStatus == null) return;
        if (isAccessibilityServiceEnabled()) {
            lockStatus.setText("Accessibility is enabled. Add the Lock icon to this Home Screen.");
            lockControl.setText("ADD LOCK ICON TO HOME SCREEN");
        } else {
            lockStatus.setText("One-time Accessibility setup is required before the Lock shortcut can work.");
            lockControl.setText("OPEN ACCESSIBILITY SETTINGS");
        }
        lockControl.setEnabled(true);
    }

    private void addHomeScreenShortcut() {
        if (!isAccessibilityServiceEnabled()) {
            openAccessibilitySettings();
            return;
        }

        ShortcutManager manager = getSystemService(ShortcutManager.class);
        if (manager == null || !manager.isRequestPinShortcutSupported()) {
            lockStatus.setText("This Home Screen launcher does not support pinned shortcuts.");
            return;
        }

        Intent launchIntent = new Intent(this, LockShortcutActivity.class);
        launchIntent.setAction(LockShortcutActivity.ACTION_LOCK_SCREEN);

        ShortcutInfo shortcut = new ShortcutInfo.Builder(this, "devicepulse_lock_screen")
                .setShortLabel("Lock")
                .setLongLabel("Lock screen")
                .setIcon(Icon.createWithResource(this, R.drawable.ic_shortcut_lock))
                .setIntent(launchIntent)
                .build();

        lockControl.setEnabled(false);
        lockStatus.setText("Requesting launcher confirmation...");
        Thread pinThread = new Thread(() -> {
            try {
                final boolean accepted = manager.requestPinShortcut(shortcut, null);
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    lockControl.setEnabled(true);
                    if (accepted) {
                        lockStatus.setText("Request sent. Accept the launcher's Add to Home Screen prompt.");
                    } else {
                        lockStatus.setText("The current launcher does not accept pinned shortcuts.");
                    }
                });
            } catch (RuntimeException exception) {
                final String errorName = exception.getClass().getSimpleName();
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    lockControl.setEnabled(true);
                    lockStatus.setText("Could not request the shortcut: " + errorName);
                });
            }
        }, "DevicePulse-ShortcutPin");
        pinThread.setDaemon(true);
        pinThread.start();
    }

    private boolean isAccessibilityServiceEnabled() {
        return LockAccessibilityService.isEnabled(this);
    }


    private void refreshDashboard() {
        updateNetwork();
        updateBattery();
        updateHardware();
    }

    private void updateNetwork() {
        networkType.setText(DeviceInfo.getNetworkType(this));
        long rx = DeviceInfo.totalDownloadedBytes();
        long tx = DeviceInfo.totalUploadedBytes();
        long now = SystemClock.elapsedRealtime();
        long rxRate = -1L;
        long txRate = -1L;

        if (rx >= 0 && tx >= 0 && previousRx >= 0 && previousTx >= 0
                && previousNetworkTime >= 0 && now > previousNetworkTime) {
            long elapsed = now - previousNetworkTime;
            rxRate = Math.max(0L, (rx - previousRx) * 1_000L / elapsed);
            txRate = Math.max(0L, (tx - previousTx) * 1_000L / elapsed);
        }
        previousRx = rx;
        previousTx = tx;
        previousNetworkTime = now;

        downloadSpeed.setText(DeviceInfo.formatSpeed(rxRate));
        uploadSpeed.setText(DeviceInfo.formatSpeed(txRate));
        totalDownload.setText(DeviceInfo.formatBytes(this, rx));
        totalUpload.setText(DeviceInfo.formatBytes(this, tx));
    }

    private void updateBattery() {
        DeviceInfo.BatteryData battery = DeviceInfo.readBattery(this);
        String percent = battery.level >= 0 ? battery.level + "%" : "Unknown";
        batteryState.setText(battery.state + " · " + percent + " · " + battery.source);
        batteryMode.setText(battery.chargeType);
        batteryPower.setText(Double.isNaN(battery.batteryPowerWatts)
                ? "Not exposed" : String.format(Locale.US, "%.2f W (battery-side estimate)", battery.batteryPowerWatts));
        batteryCurrent.setText(battery.currentMicroamps == Long.MIN_VALUE
                ? "Not exposed" : String.format(Locale.US, "%.0f mA", Math.abs(battery.currentMicroamps) / 1_000.0));
        batteryVoltage.setText(battery.voltageMillivolts <= 0
                ? "Not exposed" : String.format(Locale.US, "%.3f V", battery.voltageMillivolts / 1_000.0));
        batteryTemperature.setText(battery.temperatureTenthsC < 0
                ? "Not exposed" : String.format(Locale.US, "%.1f °C", battery.temperatureTenthsC / 10.0));
        batteryEta.setText(battery.charging
                ? DeviceInfo.formatEta(battery.timeToFullMillis)
                : (battery.full ? "Full" : "—"));
        chargerMax.setText(Double.isNaN(battery.reportedChargerMaxWatts)
                ? "Not reported by system"
                : String.format(Locale.US, "%.1f W max (system report)", battery.reportedChargerMaxWatts));
        batteryHealth.setText(battery.health);
    }

    private void updateHardware() {
        long now = SystemClock.elapsedRealtime();
        if (lastSlowRefresh != 0 && now - lastSlowRefresh < 4_000L) {
            double usage = DeviceInfo.readCpuUsagePercent();
            cpuLoadValue.setText(Double.isNaN(usage)
                    ? "Not exposed" : String.format(Locale.US, "%.0f%% (system estimate)", usage));
            return;
        }
        lastSlowRefresh = now;
        socValue.setText(DeviceInfo.getSocName());
        coreValue.setText(DeviceInfo.getCpuCoreCount());
        frequencyValue.setText(DeviceInfo.getCpuFrequency());
        double usage = DeviceInfo.readCpuUsagePercent();
        cpuLoadValue.setText(Double.isNaN(usage)
                ? "Not exposed" : String.format(Locale.US, "%.0f%% (system estimate)", usage));
        ramValue.setText(DeviceInfo.getRam(this));
        storageValue.setText(DeviceInfo.getStorage(this));
        displayValue.setText(DeviceInfo.getDisplayInfo(this));
        thermalValue.setText(DeviceInfo.getThermalStatus(this));
    }

    private void loadGpuInfo() {
        Thread thread = new Thread(() -> {
            String result = DeviceInfo.readGpuRenderer();
            handler.post(() -> {
                if (gpuValue != null) gpuValue.setText(result);
            });
        }, "DevicePulse-GPU-Info");
        thread.setDaemon(true);
        thread.start();
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
