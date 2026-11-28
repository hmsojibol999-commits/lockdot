package com.sojib.lockdot;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.text.format.Formatter;
import android.view.Display;
import android.view.WindowManager;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;

/** Local-only device readings. Unsupported values are returned as unavailable, never guessed. */
public final class DeviceInfo {
    private static long previousCpuTotal = -1L;
    private static long previousCpuIdle = -1L;

    private DeviceInfo() {
    }

    public static final class BatteryData {
        public int level = -1;
        public boolean charging;
        public boolean full;
        public String state = "Unknown";
        public String source = "Not connected";
        public String chargeType = "Not charging";
        public String health = "Unknown";
        public long currentMicroamps = Long.MIN_VALUE;
        public int voltageMillivolts = -1;
        public int temperatureTenthsC = -1;
        public double batteryPowerWatts = Double.NaN;
        public long timeToFullMillis = -1L;
        public double reportedChargerMaxWatts = Double.NaN;
    }

    public static BatteryData readBattery(Context context) {
        BatteryData data = new BatteryData();
        Intent batteryIntent = context.getApplicationContext().registerReceiver(
                null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (batteryIntent == null) return data;

        int rawLevel = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (rawLevel >= 0 && scale > 0) {
            data.level = Math.round(rawLevel * 100f / scale);
        }

        int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        data.charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
        data.full = status == BatteryManager.BATTERY_STATUS_FULL;
        if (data.full) data.state = "Full";
        else if (data.charging) data.state = "Charging";
        else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) data.state = "Discharging";
        else if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) data.state = "Not charging";
        else data.state = "Unknown";

        int plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (plugged == BatteryManager.BATTERY_PLUGGED_USB) data.source = "USB";
        else if (plugged == BatteryManager.BATTERY_PLUGGED_AC) data.source = "AC adapter";
        else if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) data.source = "Wireless";
        else if (plugged != 0) data.source = "External power";

        data.voltageMillivolts = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        data.temperatureTenthsC = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);

        int health = batteryIntent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
        data.health = healthToText(health);

        BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (manager != null) {
            data.currentMicroamps = manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            if (data.charging || data.full) {
                try {
                    data.timeToFullMillis = manager.computeChargeTimeRemaining();
                } catch (RuntimeException ignored) {
                    data.timeToFullMillis = -1L;
                }
            }
        }

        if (data.currentMicroamps != Long.MIN_VALUE && data.currentMicroamps != 0
                && data.voltageMillivolts > 0) {
            data.batteryPowerWatts = Math.abs((double) data.currentMicroamps)
                    * data.voltageMillivolts / 1_000_000_000.0;
        }

        // These are hidden Android broadcast extras. Read them only when the OS provides them.
        // Their absence is normal and does not block other charging measurements.
        int maxCurrentMicroamps = batteryIntent.getIntExtra("max_charging_current", -1);
        int maxVoltageMicrovolts = batteryIntent.getIntExtra("max_charging_voltage", -1);
        if (maxCurrentMicroamps > 0 && maxVoltageMicrovolts > 0) {
            data.reportedChargerMaxWatts = (double) maxCurrentMicroamps
                    * maxVoltageMicrovolts / 1_000_000_000_000.0;
        }

        if (data.charging || data.full) {
            data.chargeType = readChargeType();
        }
        return data;
    }

    private static String healthToText(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Overheat";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Over voltage";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "Unspecified issue";
            case BatteryManager.BATTERY_HEALTH_COLD: return "Cold";
            default: return "Unknown";
        }
    }

    private static String readChargeType() {
        String[] paths = {
                "/sys/class/power_supply/battery/real_type",
                "/sys/class/power_supply/usb/real_type",
                "/sys/class/qcom-battery/real_type",
                "/sys/class/power_supply/battery/charge_type",
                "/sys/class/power_supply/usb/usb_type",
                "/sys/class/power_supply/battery/usb_type",
                "/sys/class/power_supply/battery/fast_charge"
        };
        for (String path : paths) {
            String value = readText(path);
            if (value == null || value.trim().isEmpty()) continue;
            String normalized = value.trim().toUpperCase(Locale.US);
            if (normalized.contains("SVOOC") || normalized.contains("SUPERVOOC")
                    || normalized.contains("VOOC") || normalized.contains("TURBO")) {
                return "Turbo / proprietary fast (device report)";
            }
            if (normalized.contains("HVDCP_3") || normalized.contains("QC3")) {
                return "Quick Charge 3.0 (device report)";
            }
            if (normalized.contains("HVDCP_2") || normalized.contains("QC2")) {
                return "Quick Charge 2.0 (device report)";
            }
            if (normalized.contains("HVDCP") || normalized.contains("QUICK_CHARGE")) {
                return "Qualcomm Quick Charge (device report)";
            }
            if (normalized.contains("USB_PD") || normalized.equals("PD") || normalized.contains("PPS")) {
                return "USB Power Delivery (device report)";
            }
            if (normalized.contains("DCP")) return "Dedicated USB charger (device report)";
            if (normalized.contains("USB")) return "USB charging (device report)";
            return "Device report: " + value.trim();
        }
        return "Turbo/Quick label not exposed";
    }

    public static String getNetworkType(Context context) {
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return "Unavailable";
            Network network = manager.getActiveNetwork();
            if (network == null) return "Offline";
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            if (capabilities == null) return "Connected";
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile data";
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) return "Bluetooth";
            return "Connected";
        } catch (SecurityException exception) {
            return "Permission unavailable";
        }
    }

    public static long totalDownloadedBytes() {
        return TrafficStats.getTotalRxBytes();
    }

    public static long totalUploadedBytes() {
        return TrafficStats.getTotalTxBytes();
    }

    public static String formatBytes(Context context, long bytes) {
        if (bytes < 0) return "Not available";
        return Formatter.formatFileSize(context, bytes);
    }

    public static String formatSpeed(long bytesPerSecond) {
        if (bytesPerSecond < 0) return "Not available";
        double mbps = bytesPerSecond * 8.0 / 1_000_000.0;
        double megabytesPerSecond = bytesPerSecond / 1_000_000.0;
        return String.format(Locale.US, "%.2f Mbps  ·  %.2f MB/s", mbps, megabytesPerSecond);
    }

    public static String getSocName() {
        String model = Build.MODEL == null ? "" : Build.MODEL;
        String upper = model.toUpperCase(Locale.US);
        if (upper.contains("M2012K11AI") || upper.contains("MI 11X")) {
            return "Qualcomm Snapdragon 870 (Kryo 585)";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            String soc = Build.SOC_MODEL;
            String manufacturer = Build.SOC_MANUFACTURER;
            if (soc != null && !soc.trim().isEmpty()) {
                String combined = (manufacturer == null || manufacturer.trim().isEmpty())
                        ? soc : manufacturer + " " + soc;
                if (combined.toUpperCase(Locale.US).contains("SM8250-AC")) {
                    return "Qualcomm Snapdragon 870";
                }
                return combined;
            }
        }
        return Build.HARDWARE == null || Build.HARDWARE.trim().isEmpty() ? "Not exposed" : Build.HARDWARE;
    }

    public static String getCpuCoreCount() {
        return Runtime.getRuntime().availableProcessors() + " logical cores";
    }

    public static String getCpuFrequency() {
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        double currentTotal = 0.0;
        double maxTotal = 0.0;
        int currentCount = 0;
        int maxCount = 0;
        for (int core = 0; core < cores; core++) {
            String base = "/sys/devices/system/cpu/cpu" + core + "/cpufreq/";
            long current = readLong(base + "scaling_cur_freq");
            long maximum = readLong(base + "cpuinfo_max_freq");
            if (current > 0) {
                currentTotal += current;
                currentCount++;
            }
            if (maximum > 0) {
                maxTotal += maximum;
                maxCount++;
            }
        }
        if (currentCount == 0) return "Frequency not exposed";
        double currentGhz = currentTotal / currentCount / 1_000_000.0;
        if (maxCount == 0) return String.format(Locale.US, "%.2f GHz average", currentGhz);
        double maxGhz = maxTotal / maxCount / 1_000_000.0;
        return String.format(Locale.US, "%.2f GHz avg  ·  %.2f GHz max", currentGhz, maxGhz);
    }

    public static synchronized double readCpuUsagePercent() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = reader.readLine();
            if (line == null || !line.startsWith("cpu ")) return Double.NaN;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 5) return Double.NaN;
            long total = 0L;
            // Count user through steal; guest fields are already included in user/nice.
            for (int index = 1; index < Math.min(parts.length, 9); index++) {
                total += Long.parseLong(parts[index]);
            }
            long idle = Long.parseLong(parts[4]);
            if (parts.length > 5) idle += Long.parseLong(parts[5]);
            if (previousCpuTotal < 0 || total <= previousCpuTotal) {
                previousCpuTotal = total;
                previousCpuIdle = idle;
                return Double.NaN;
            }
            long totalDelta = total - previousCpuTotal;
            long idleDelta = idle - previousCpuIdle;
            previousCpuTotal = total;
            previousCpuIdle = idle;
            if (totalDelta <= 0) return Double.NaN;
            return Math.max(0.0, Math.min(100.0,
                    (totalDelta - idleDelta) * 100.0 / totalDelta));
        } catch (Exception ignored) {
            return Double.NaN;
        }
    }

    public static String readGpuRenderer() {
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext context = EGL14.EGL_NO_CONTEXT;
        EGLSurface surface = EGL14.EGL_NO_SURFACE;
        boolean initialized = false;
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (display == EGL14.EGL_NO_DISPLAY) return fallbackGpu();
            int[] version = new int[2];
            initialized = EGL14.eglInitialize(display, version, 0, version, 1);
            if (!initialized) return fallbackGpu();

            int[] configAttributes = {
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] configCount = new int[1];
            if (!EGL14.eglChooseConfig(display, configAttributes, 0,
                    configs, 0, configs.length, configCount, 0) || configCount[0] == 0) {
                return fallbackGpu();
            }

            int[] contextAttributes = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE};
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    contextAttributes, 0);
            if (context == EGL14.EGL_NO_CONTEXT) return fallbackGpu();

            int[] surfaceAttributes = {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE};
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttributes, 0);
            if (surface == EGL14.EGL_NO_SURFACE) return fallbackGpu();
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return fallbackGpu();

            String renderer = GLES20.glGetString(GLES20.GL_RENDERER);
            String vendor = GLES20.glGetString(GLES20.GL_VENDOR);
            String versionString = GLES20.glGetString(GLES20.GL_VERSION);
            StringBuilder result = new StringBuilder();
            if (renderer != null && !renderer.trim().isEmpty()) result.append(renderer.trim());
            if (vendor != null && !vendor.trim().isEmpty()
                    && (renderer == null || !renderer.toLowerCase(Locale.US).contains(vendor.toLowerCase(Locale.US)))) {
                if (result.length() > 0) result.append(" · ");
                result.append(vendor.trim());
            }
            if (result.length() == 0) return fallbackGpu();
            if (versionString != null && !versionString.trim().isEmpty()) {
                result.append("\n").append(versionString.trim());
            }
            return result.toString();
        } catch (Throwable ignored) {
            return fallbackGpu();
        } finally {
            try {
                if (display != EGL14.EGL_NO_DISPLAY) EGL14.eglMakeCurrent(display,
                        EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (display != EGL14.EGL_NO_DISPLAY && surface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, surface);
                }
                if (display != EGL14.EGL_NO_DISPLAY && context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, context);
                }
                if (display != EGL14.EGL_NO_DISPLAY && initialized) EGL14.eglTerminate(display);
            } catch (Throwable ignored) {
                // Cleanup is best effort; device information remains read-only.
            }
        }
    }

    private static String fallbackGpu() {
        String model = Build.MODEL == null ? "" : Build.MODEL.toUpperCase(Locale.US);
        if (model.contains("M2012K11AI") || model.contains("MI 11X")) return "Qualcomm Adreno 650 (device specification)";
        return "GPU renderer not exposed";
    }

    public static String getRam(Context context) {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return "Not available";
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        long total = info.totalMem;
        long used = Math.max(0L, total - info.availMem);
        return Formatter.formatFileSize(context, used) + " used / "
                + Formatter.formatFileSize(context, total) + " total";
    }

    public static String getStorage(Context context) {
        try {
            StatFs stats = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long total = stats.getTotalBytes();
            long free = stats.getAvailableBytes();
            long used = Math.max(0L, total - free);
            return Formatter.formatFileSize(context, used) + " used / "
                    + Formatter.formatFileSize(context, total) + " total";
        } catch (Exception exception) {
            return "Not available";
        }
    }

    public static String getDisplayInfo(Context context) {
        try {
            WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (manager == null) return "Not available";
            Display display = manager.getDefaultDisplay();
            if (display == null) return "Not available";
            Display.Mode mode = display.getMode();
            return mode.getPhysicalWidth() + " × " + mode.getPhysicalHeight()
                    + " · " + Math.round(display.getRefreshRate()) + " Hz";
        } catch (Exception exception) {
            return "Not available";
        }
    }

    public static String getThermalStatus(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Not available";
        PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (manager == null) return "Not available";
        try {
            switch (manager.getCurrentThermalStatus()) {
                case PowerManager.THERMAL_STATUS_NONE: return "Nominal";
                case PowerManager.THERMAL_STATUS_LIGHT: return "Light";
                case PowerManager.THERMAL_STATUS_MODERATE: return "Moderate";
                case PowerManager.THERMAL_STATUS_SEVERE: return "Severe";
                case PowerManager.THERMAL_STATUS_CRITICAL: return "Critical";
                case PowerManager.THERMAL_STATUS_EMERGENCY: return "Emergency";
                case PowerManager.THERMAL_STATUS_SHUTDOWN: return "Shutdown threshold";
                default: return "Unknown";
            }
        } catch (RuntimeException exception) {
            return "Not exposed";
        }
    }

    public static String formatEta(long millis) {
        if (millis < 0) return "Not available";
        long minutes = Math.max(0L, millis / 60_000L);
        long hours = minutes / 60L;
        long remaining = minutes % 60L;
        if (hours > 0) return hours + "h " + remaining + "m";
        return remaining + " min";
    }

    private static long readLong(String path) {
        String value = readText(path);
        if (value == null) return -1L;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException exception) {
            return -1L;
        }
    }

    private static String readText(String path) {
        File file = new File(path);
        if (!file.canRead()) return null;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            return reader.readLine();
        } catch (IOException | SecurityException exception) {
            return null;
        }
    }
}
