package com.sojib.lockdot;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
    private long lastSlowRefresh;

    private TextView batteryState;
    private TextView batteryMode;
    private TextView batteryPower;
    private TextView batteryCurrent;
    private TextView batteryVoltage;
    private TextView batteryTemperature;
    private TextView batteryEta;
    private TextView batteryNextPercent;
    private TextView batteryEstimateSource;
    private TextView batteryHealth;
    private TextView chargerMax;

    private TextView deviceValue;
    private TextView socValue;
    private TextView cpuArchitectureValue;
    private TextView coreValue;
    private TextView frequencyValue;
    private TextView cpuLoadValue;
    private TextView cpuTemperatureValue;
    private TextView gpuValue;
    private TextView gpuFrequencyValue;
    private TextView gpuLoadValue;
    private TextView gpuTemperatureValue;
    private TextView ramValue;
    private TextView storageValue;
    private TextView displayValue;
    private TextView thermalValue;

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            refreshDashboard();
            handler.postDelayed(this, 2_000L);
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
        refreshDashboard();
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, 2_000L);
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(refreshRunnable);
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
        subtitle.setText("Charging and device performance");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(13);
        LinearLayout.LayoutParams subParams = params(-1, -2);
        subParams.topMargin = dp(3);
        root.addView(subtitle, subParams);

        LinearLayout batteryCard = createCard();
        addCardTo(root, batteryCard, "CHARGING MONITOR");
        batteryState = addRow(batteryCard, "Battery", "Checking...");
        batteryMode = addRow(batteryCard, "Charging type", "Checking...");
        batteryPower = addRow(batteryCard, "Battery power (estimate)", "Checking...");
        batteryCurrent = addRow(batteryCard, "Battery current", "Checking...");
        batteryVoltage = addRow(batteryCard, "Battery voltage", "Checking...");
        batteryTemperature = addRow(batteryCard, "Battery temperature", "Checking...");
        batteryEta = addRow(batteryCard, "Estimated time to 100%", "Checking...");
        batteryNextPercent = addRow(batteryCard, "Estimated time to next 1%", "Checking...");
        batteryEstimateSource = addRow(batteryCard, "Estimate source", "Checking...");
        chargerMax = addRow(batteryCard, "Charger capability", "Not reported");
        batteryHealth = addRow(batteryCard, "Battery health", "Checking...");
        TextView chargingNote = smallText(
                "Charge times are estimates from Android battery data. Charging speed changes with temperature, battery level and phone usage. Unsupported readings are not guessed.");
        LinearLayout.LayoutParams chargingNoteParams = params(-1, -2);
        chargingNoteParams.topMargin = dp(8);
        batteryCard.addView(chargingNote, chargingNoteParams);

        LinearLayout hardwareCard = createCard();
        addCardTo(root, hardwareCard, "DEVICE PERFORMANCE");
        deviceValue = addRow(hardwareCard, "Device", "Checking...");
        socValue = addRow(hardwareCard, "Processor / SoC", "Checking...");
        cpuArchitectureValue = addRow(hardwareCard, "CPU architecture", "Checking...");
        coreValue = addRow(hardwareCard, "CPU cores", "Checking...");
        frequencyValue = addRow(hardwareCard, "CPU frequency", "Checking...");
        cpuLoadValue = addRow(hardwareCard, "CPU load", "Checking...");
        cpuTemperatureValue = addRow(hardwareCard, "CPU / SoC temperature", "Checking...");
        gpuValue = addRow(hardwareCard, "GPU renderer", "Reading graphics driver...");
        gpuFrequencyValue = addRow(hardwareCard, "GPU frequency", "Checking...");
        gpuLoadValue = addRow(hardwareCard, "GPU load", "Checking...");
        gpuTemperatureValue = addRow(hardwareCard, "GPU temperature", "Checking...");
        ramValue = addRow(hardwareCard, "RAM (OS-visible)", "Checking...");
        storageValue = addRow(hardwareCard, "Internal storage", "Checking...");
        displayValue = addRow(hardwareCard, "Display", "Checking...");
        thermalValue = addRow(hardwareCard, "System thermal status", "Checking...");
        TextView hardwareNote = smallText(
                "Device readings use Android APIs and readable hardware-driver data. Some manufacturers hide CPU frequency, GPU load or chip temperatures; those values are shown as unavailable instead of guessed.");
        LinearLayout.LayoutParams hardwareNoteParams = params(-1, -2);
        hardwareNoteParams.topMargin = dp(8);
        hardwareCard.addView(hardwareNote, hardwareNoteParams);

        TextView footer = smallText("Offline · No account · No ads · No background monitoring");
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = params(-1, -2);
        footerParams.topMargin = dp(20);
        root.addView(footer, footerParams);

        return scroll;
    }

    private void addCardTo(LinearLayout root, LinearLayout card, String title) {
        LinearLayout.LayoutParams cardParams = params(-1, -2);
        cardParams.topMargin = dp(14);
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

    private void refreshDashboard() {
        updateBattery();
        updateHardware();
    }

    private void updateBattery() {
        DeviceInfo.BatteryData battery = DeviceInfo.readBattery(this);
        ChargeEstimator.Estimate estimate = ChargeEstimator.read(this, battery);

        String percent = battery.level >= 0 ? battery.level + "%" : "Unknown";
        batteryState.setText(battery.state + " · " + percent + " · " + battery.source);
        batteryMode.setText(battery.chargeType);
        batteryPower.setText(Double.isNaN(battery.batteryPowerWatts)
                ? "Not exposed"
                : String.format(Locale.US, "%.2f W (battery-side estimate)", battery.batteryPowerWatts));
        batteryCurrent.setText(battery.currentMicroamps == Long.MIN_VALUE
                ? "Not exposed"
                : String.format(Locale.US, "%.0f mA", Math.abs(battery.currentMicroamps) / 1_000.0));
        batteryVoltage.setText(battery.voltageMillivolts <= 0
                ? "Not exposed"
                : String.format(Locale.US, "%.3f V", battery.voltageMillivolts / 1_000.0));
        batteryTemperature.setText(battery.temperatureTenthsC < 0
                ? "Not exposed"
                : String.format(Locale.US, "%.1f °C", battery.temperatureTenthsC / 10.0));

        if (battery.full || battery.level >= 100) {
            batteryEta.setText("Fully charged");
            batteryNextPercent.setText("Fully charged");
        } else if (!battery.charging) {
            batteryEta.setText("Not charging");
            batteryNextPercent.setText("Not charging");
        } else {
            batteryEta.setText(ChargeEstimator.formatDuration(estimate.timeToFullMillis));
            batteryNextPercent.setText(ChargeEstimator.formatDuration(estimate.timeToNextPercentMillis));
        }

        batteryEstimateSource.setText(estimate.source);
        chargerMax.setText(Double.isNaN(battery.reportedChargerMaxWatts)
                ? "Not reported by system"
                : String.format(Locale.US, "%.1f W max (system report)", battery.reportedChargerMaxWatts));
        batteryHealth.setText(battery.health);
    }

    private void updateHardware() {
        long now = SystemClock.elapsedRealtime();
        double usage = DeviceInfo.readCpuUsagePercent();
        cpuLoadValue.setText(Double.isNaN(usage)
                ? "Not exposed by kernel"
                : String.format(Locale.US, "%.0f%% (system-wide estimate)", usage));

        double gpuLoad = DeviceInfo.readGpuLoadPercent();
        gpuLoadValue.setText(Double.isNaN(gpuLoad)
                ? "Not exposed by GPU driver"
                : String.format(Locale.US, "%.0f%% (driver counter)", gpuLoad));

        if (lastSlowRefresh != 0 && now - lastSlowRefresh < 4_000L) return;
        lastSlowRefresh = now;
        deviceValue.setText(DeviceInfo.getDeviceName());
        socValue.setText(DeviceInfo.getSocName());
        cpuArchitectureValue.setText(DeviceInfo.getCpuArchitecture());
        coreValue.setText(DeviceInfo.getCpuCoreCount());
        frequencyValue.setText(DeviceInfo.getCpuFrequency());
        cpuTemperatureValue.setText(DeviceInfo.getCpuTemperature());
        gpuFrequencyValue.setText(DeviceInfo.getGpuFrequency());
        gpuTemperatureValue.setText(DeviceInfo.getGpuTemperature());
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
