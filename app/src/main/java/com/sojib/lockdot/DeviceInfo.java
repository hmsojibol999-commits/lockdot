package com.sojib.lockdot;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.text.format.Formatter;
import android.view.Display;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Device-independent readings using public Android APIs and readable kernel nodes only. */
public final class DeviceInfo {
    private static long previousCpuTotal = -1L;
    private static long previousCpuIdle = -1L;
    private static long previousGpuBusy = -1L;
    private static long previousGpuTotal = -1L;
    private static String previousGpuCounterPath = "";

    private DeviceInfo() { }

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
        try {
            Intent batteryIntent = context.getApplicationContext().registerReceiver(
                    null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent == null) return data;

            int rawLevel = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (rawLevel >= 0 && scale > 0) data.level = Math.round(rawLevel * 100f / scale);

            int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            data.charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
            data.full = status == BatteryManager.BATTERY_STATUS_FULL;
            if (data.full) data.state = "Full";
            else if (data.charging) data.state = "Charging";
            else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) data.state = "Discharging";
            else if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) data.state = "Not charging";

            int plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            if (plugged == BatteryManager.BATTERY_PLUGGED_USB) data.source = "USB";
            else if (plugged == BatteryManager.BATTERY_PLUGGED_AC) data.source = "AC adapter";
            else if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) data.source = "Wireless";
            else if (plugged != 0) data.source = "External power";

            data.voltageMillivolts = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            data.temperatureTenthsC = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            data.health = healthToText(batteryIntent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1));

            BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            if (manager != null) {
                try { data.currentMicroamps = manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW); }
                catch (RuntimeException ignored) { data.currentMicroamps = Long.MIN_VALUE; }
                if (data.charging || data.full) {
                    try { data.timeToFullMillis = manager.computeChargeTimeRemaining(); }
                    catch (RuntimeException ignored) { data.timeToFullMillis = -1L; }
                }
            }

            if (data.currentMicroamps != Long.MIN_VALUE && data.currentMicroamps != 0
                    && data.voltageMillivolts > 0) {
                data.batteryPowerWatts = Math.abs((double) data.currentMicroamps)
                        * data.voltageMillivolts / 1_000_000_000.0;
            }

            int maxCurrentMicroamps = batteryIntent.getIntExtra("max_charging_current", -1);
            int maxVoltageMicrovolts = batteryIntent.getIntExtra("max_charging_voltage", -1);
            if (maxCurrentMicroamps > 0 && maxVoltageMicrovolts > 0) {
                data.reportedChargerMaxWatts = (double) maxCurrentMicroamps
                        * maxVoltageMicrovolts / 1_000_000_000_000.0;
            }
            if (data.charging || data.full) data.chargeType = readChargeType();
        } catch (RuntimeException ignored) {
            // Keep explicit unknown values when a vendor battery service fails.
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
                    || normalized.contains("VOOC") || normalized.contains("TURBO")) return "Turbo / proprietary fast (device report)";
            if (normalized.contains("HVDCP_3") || normalized.contains("QC3")) return "Quick Charge 3.0 (device report)";
            if (normalized.contains("HVDCP_2") || normalized.contains("QC2")) return "Quick Charge 2.0 (device report)";
            if (normalized.contains("HVDCP") || normalized.contains("QUICK_CHARGE")) return "Qualcomm Quick Charge (device report)";
            if (normalized.contains("USB_PD") || normalized.equals("PD") || normalized.contains("PPS")) return "USB Power Delivery (device report)";
            if (normalized.contains("DCP")) return "Dedicated USB charger (device report)";
            if (normalized.contains("USB")) return "USB charging (device report)";
            return "Device report: " + value.trim();
        }
        return "Fast-charge label not exposed";
    }

    public static String getDeviceName() {
        String manufacturer = clean(Build.MANUFACTURER);
        String model = clean(Build.MODEL);
        if (manufacturer.isEmpty()) return model.isEmpty() ? "Not exposed" : model;
        if (model.isEmpty() || model.toLowerCase(Locale.US).startsWith(manufacturer.toLowerCase(Locale.US))) return model.isEmpty() ? manufacturer : model;
        return manufacturer + " " + model;
    }

    public static String getSocName() {
        String socModel = "";
        String socMaker = "";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            socModel = clean(Build.SOC_MODEL);
            socMaker = clean(Build.SOC_MANUFACTURER);
            if (isUnknown(socModel)) socModel = "";
            if (isUnknown(socMaker)) socMaker = "";
        }
        String cpuInfo = readCpuInfoValue("Hardware");
        if (cpuInfo.isEmpty()) cpuInfo = readCpuInfoValue("model name");
        if (cpuInfo.isEmpty()) cpuInfo = readCpuInfoValue("Processor");
        String hardware = clean(Build.HARDWARE);
        String board = clean(Build.BOARD);

        // 1) Public marketing name from a real chipset code reported by this phone.
        String[] candidates = {socModel, cpuInfo, board, hardware};
        for (String candidate : candidates) {
            if (candidate.isEmpty() || isUnknown(candidate)) continue;
            String marketing = SocNames.lookup(candidate);
            if (marketing != null) {
                marketing = SocNames.refine(marketing, readMaxCpuFreqKhz());
                String code = candidate.equalsIgnoreCase(marketing) ? "" : " (" + candidate + ")";
                return marketing + code;
            }
        }
        // 2) Raw value from Android when the code is not in the lookup table.
        if (!socModel.isEmpty()) return socMaker.isEmpty() ? socModel : socMaker + " " + socModel;
        if (!cpuInfo.isEmpty() && !isGenericCpuInfo(cpuInfo)) return cpuInfo;
        if (!hardware.isEmpty() && !isUnknown(hardware) && !isGenericCpuInfo(hardware)) return hardware + " (platform identifier)";
        return "SoC model not exposed by Android";
    }

    private static long readMaxCpuFreqKhz() {
        long best = -1L;
        int cores = Math.max(1, Math.min(128, Runtime.getRuntime().availableProcessors()));
        for (int i = 0; i < cores; i++) {
            String base = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/";
            long value = readLong(base + "cpuinfo_max_freq");
            if (value <= 0) value = readLong(base + "scaling_max_freq");
            if (value > best) best = value;
        }
        return best;
    }

    public static String getCpuArchitecture() {
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis == null || abis.length == 0) return "Not exposed";
        return abis[0] + (abis.length > 1 ? " (" + abis.length + " supported ABIs)" : "");
    }

    public static String getCpuCoreCount() {
        int online = countCpuList(readText("/sys/devices/system/cpu/online"));
        if (online <= 0) online = countCpuList(readText("/sys/devices/system/cpu/present"));
        if (online <= 0) online = Runtime.getRuntime().availableProcessors();
        return online > 0 ? online + " logical cores" : "Core count not exposed";
    }

    private static int countCpuList(String value) {
        if (value == null || value.trim().isEmpty()) return -1;
        try {
            int count = 0;
            for (String item : value.trim().split(",")) {
                String[] range = item.trim().split("-");
                int start = Integer.parseInt(range[0]);
                int end = range.length > 1 ? Integer.parseInt(range[1]) : start;
                if (end < start || end - start > 512) return -1;
                count += end - start + 1;
            }
            return count;
        } catch (RuntimeException ignored) { return -1; }
    }

    public static String getCpuFrequency() {
        List<File> policies = new ArrayList<>();
        File policyRoot = new File("/sys/devices/system/cpu/cpufreq");
        File[] policyFiles = policyRoot.listFiles();
        if (policyFiles != null) {
            for (File file : policyFiles) if (file.isDirectory() && file.getName().startsWith("policy")) policies.add(file);
        }
        if (policies.isEmpty()) {
            int cores = Math.max(1, Math.min(128, Runtime.getRuntime().availableProcessors()));
            for (int i = 0; i < cores; i++) {
                File dir = new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq");
                if (dir.isDirectory()) policies.add(dir);
            }
        }
        double currentTotal = 0.0;
        int currentCount = 0;
        long maxHz = -1L;
        for (File policy : policies) {
            long current = readLong(new File(policy, "scaling_cur_freq").getPath());
            if (current <= 0) current = readLong(new File(policy, "cpuinfo_cur_freq").getPath());
            long maximum = readLong(new File(policy, "cpuinfo_max_freq").getPath());
            if (maximum <= 0) maximum = readLong(new File(policy, "scaling_max_freq").getPath());
            if (current > 0) { currentTotal += current; currentCount++; }
            if (maximum > maxHz) maxHz = maximum;
        }
        if (currentCount == 0 && maxHz <= 0) return "Frequency hidden by kernel / vendor";
        String currentText = currentCount > 0
                ? String.format(Locale.US, "Avg now %.2f GHz", currentTotal / currentCount / 1_000_000.0)
                : "Current speed hidden";
        String maxText = maxHz > 0 ? String.format(Locale.US, "Max %.2f GHz", maxHz / 1_000_000.0) : "Max speed hidden";
        return currentText + " · " + maxText;
    }

    public static synchronized double readCpuUsagePercent() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = reader.readLine();
            if (line == null || !line.startsWith("cpu ")) return Double.NaN;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 5) return Double.NaN;
            long total = 0L;
            for (int i = 1; i < Math.min(parts.length, 9); i++) total += Long.parseLong(parts[i]);
            long idle = Long.parseLong(parts[4]);
            if (parts.length > 5) idle += Long.parseLong(parts[5]);
            if (previousCpuTotal < 0 || total <= previousCpuTotal) {
                previousCpuTotal = total; previousCpuIdle = idle; return Double.NaN;
            }
            long totalDelta = total - previousCpuTotal;
            long idleDelta = idle - previousCpuIdle;
            previousCpuTotal = total; previousCpuIdle = idle;
            if (totalDelta <= 0) return Double.NaN;
            return Math.max(0.0, Math.min(100.0, (totalDelta - idleDelta) * 100.0 / totalDelta));
        } catch (Exception ignored) { return Double.NaN; }
    }

    public static String readGpuRenderer() {
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext context = EGL14.EGL_NO_CONTEXT;
        EGLSurface surface = EGL14.EGL_NO_SURFACE;
        boolean initialized = false;
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (display == EGL14.EGL_NO_DISPLAY) return "GPU renderer not exposed";
            int[] version = new int[2];
            initialized = EGL14.eglInitialize(display, version, 0, version, 1);
            if (!initialized) return "GPU renderer not exposed";
            int[] attrs = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE};
            EGLConfig[] configs = new EGLConfig[1];
            int[] count = new int[1];
            if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) || count[0] == 0) return "GPU renderer not exposed";
            int[] contextAttrs = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE};
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttrs, 0);
            if (context == EGL14.EGL_NO_CONTEXT) return "GPU renderer not exposed";
            int[] surfaceAttrs = {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE};
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttrs, 0);
            if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) return "GPU renderer not exposed";
            String renderer = GLES20.glGetString(GLES20.GL_RENDERER);
            String vendor = GLES20.glGetString(GLES20.GL_VENDOR);
            String glVersion = GLES20.glGetString(GLES20.GL_VERSION);
            if (renderer == null || renderer.trim().isEmpty()) return "GPU renderer not exposed";
            StringBuilder result = new StringBuilder(renderer.trim());
            if (vendor != null && !vendor.trim().isEmpty() && !renderer.toLowerCase(Locale.US).contains(vendor.toLowerCase(Locale.US))) result.append(" · ").append(vendor.trim());
            if (glVersion != null && !glVersion.trim().isEmpty()) result.append("\n").append(glVersion.trim());
            return result.toString();
        } catch (Throwable ignored) {
            return "GPU renderer not exposed";
        } finally {
            try {
                if (display != EGL14.EGL_NO_DISPLAY) EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (display != EGL14.EGL_NO_DISPLAY && surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface);
                if (display != EGL14.EGL_NO_DISPLAY && context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
                if (display != EGL14.EGL_NO_DISPLAY && initialized) EGL14.eglTerminate(display);
            } catch (Throwable ignored) { }
        }
    }

    public static String getGpuFrequency() {
        for (File dir : getGpuDirectories()) {
            long current = readLong(new File(dir, "cur_freq").getPath());
            long maximum = readLong(new File(dir, "max_freq").getPath());
            if (current <= 0) current = readLong(new File(dir, "gpuclk").getPath());
            if (maximum <= 0) maximum = readLong(new File(dir, "max_gpuclk").getPath());
            String currentText = current > 0 ? formatFrequency(current) : "Current speed hidden";
            String maxText = maximum > 0 ? formatFrequency(maximum) : "Max speed hidden";
            if (current > 0 || maximum > 0) return currentText + " · " + maxText;
        }
        return "Not exposed by GPU driver";
    }

    public static synchronized double readGpuLoadPercent() {
        String[] percentPaths = {
                "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage"
        };
        for (String path : percentPaths) {
            double value = readSingleNumber(path);
            if (value >= 0 && value <= 100) return value;
        }
        for (File dir : getGpuDirectories()) {
            double direct = readSingleNumber(new File(dir, "gpu_busy_percentage").getPath());
            if (direct >= 0 && direct <= 100) return direct;
            long busy = readLong(new File(dir, "busy_time").getPath());
            long total = readLong(new File(dir, "total_time").getPath());
            if (busy >= 0 && total > 0) {
                double result = sampleGpuCounter(dir.getPath(), busy, total);
                if (!Double.isNaN(result)) return result;
            }
            String gpubusy = readText(new File(dir, "gpubusy").getPath());
            double fromPair = readGpuBusyPair(dir.getPath() + "/gpubusy", gpubusy);
            if (!Double.isNaN(fromPair)) return fromPair;
        }
        String kgslPair = readText("/sys/class/kgsl/kgsl-3d0/gpubusy");
        double result = readGpuBusyPair("/sys/class/kgsl/kgsl-3d0/gpubusy", kgslPair);
        return Double.isNaN(result) ? Double.NaN : result;
    }

    private static double readGpuBusyPair(String key, String text) {
        if (text == null) return Double.NaN;
        String[] values = text.trim().split("\\s+");
        if (values.length < 2) return Double.NaN;
        try {
            long busy = Long.parseLong(values[0]);
            long total = Long.parseLong(values[1]);
            if (busy < 0 || total <= 0) return Double.NaN;
            return sampleGpuCounter(key, busy, total);
        } catch (NumberFormatException ignored) { return Double.NaN; }
    }

    private static double sampleGpuCounter(String key, long busy, long total) {
        if (key.equals(previousGpuCounterPath) && previousGpuBusy >= 0 && previousGpuTotal >= 0
                && busy >= previousGpuBusy && total > previousGpuTotal) {
            long busyDelta = busy - previousGpuBusy;
            long totalDelta = total - previousGpuTotal;
            previousGpuBusy = busy; previousGpuTotal = total;
            if (totalDelta <= 0) return Double.NaN;
            return Math.max(0.0, Math.min(100.0, busyDelta * 100.0 / totalDelta));
        }
        previousGpuCounterPath = key;
        previousGpuBusy = busy;
        previousGpuTotal = total;
        return Double.NaN;
    }

    private static List<File> getGpuDirectories() {
        List<File> result = new ArrayList<>();
        addIfGpu(result, new File("/sys/class/kgsl/kgsl-3d0"));
        addIfGpu(result, new File("/sys/class/misc/mali0/device"));
        File root = new File("/sys/class/devfreq");
        File[] children = root.listFiles();
        if (children != null) for (File child : children) if (child.isDirectory()) addIfGpu(result, child);
        return result;
    }

    private static void addIfGpu(List<File> result, File dir) {
        if (dir == null || !dir.isDirectory()) return;
        String name = (dir.getName() + " " + clean(readText(new File(dir, "name").getPath()))).toLowerCase(Locale.US);
        boolean match = name.contains("gpu") || name.contains("mali") || name.contains("kgsl")
                || name.contains("adreno") || name.contains("3d");
        if (match && !name.contains("gpubw") && !result.contains(dir)) result.add(dir);
    }

    public static String getRam(Context context) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) return "Not available";
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            long total = info.totalMem;
            long available = info.availMem;
            if (total <= 0) return "Not exposed by Android";
            long used = Math.max(0L, total - available);
            int percent = (int) Math.min(100L, Math.round(used * 100.0 / total));
            return Formatter.formatFileSize(context, used) + " used / " + Formatter.formatFileSize(context, total)
                    + " total (" + percent + "% used) · " + Formatter.formatFileSize(context, available) + " available";
        } catch (RuntimeException ignored) { return "Not available"; }
    }

    public static String getStorage(Context context) {
        try {
            StatFs stats = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long total = stats.getTotalBytes();
            long free = stats.getAvailableBytes();
            long used = Math.max(0L, total - free);
            return Formatter.formatFileSize(context, used) + " used / " + Formatter.formatFileSize(context, total) + " total";
        } catch (Exception ignored) { return "Not available"; }
    }

    public static String getDisplayInfo(Context context) {
        try {
            WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (manager == null) return "Not available";
            Display display = manager.getDefaultDisplay();
            if (display == null) return "Not available";
            Display.Mode mode = display.getMode();
            return mode.getPhysicalWidth() + " × " + mode.getPhysicalHeight() + " · " + Math.round(display.getRefreshRate()) + " Hz";
        } catch (Exception ignored) { return "Not available"; }
    }

    public static String getCpuTemperature() { return readThermalTemperature(false); }
    public static String getGpuTemperature() { return readThermalTemperature(true); }

    private static String readThermalTemperature(boolean gpu) {
        File[] zones = new File("/sys/class/thermal").listFiles();
        if (zones == null) return "Not exposed by device";
        double highest = Double.NaN;
        for (File zone : zones) {
            if (!zone.getName().startsWith("thermal_zone")) continue;
            String type = clean(readText(new File(zone, "type").getPath())).toLowerCase(Locale.US);
            boolean matches = gpu
                    ? (type.contains("gpu") || type.contains("mali") || type.contains("kgsl") || type.contains("adreno") || type.contains("graphics"))
                    : (type.contains("cpu") || type.contains("soc") || type.contains("cluster") || type.contains("little")
                        || type.contains("big") || type.contains("prime") || type.contains("gold") || type.contains("silver"));
            if (!matches) continue;
            String raw = readText(new File(zone, "temp").getPath());
            if (raw == null) continue;
            try {
                double value = Double.parseDouble(raw.trim());
                if (Math.abs(value) > 1000.0) value /= 1000.0;
                if (value >= -20.0 && value <= 150.0 && (Double.isNaN(highest) || value > highest)) highest = value;
            } catch (NumberFormatException ignored) { }
        }
        return Double.isNaN(highest) ? "Not exposed by device" : String.format(Locale.US, "%.1f °C (kernel sensor)", highest);
    }

    public static String getThermalStatus(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Not available on this Android version";
        try {
            PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (manager == null) return "Not available";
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
        } catch (RuntimeException ignored) { return "Not exposed by Android"; }
    }

    public static String formatEta(long millis) {
        if (millis < 0) return "Not available";
        long minutes = Math.max(0L, millis / 60_000L);
        long hours = minutes / 60L;
        long remaining = minutes % 60L;
        return hours > 0 ? hours + "h " + remaining + "m" : remaining + " min";
    }

    private static String readCpuInfoValue(String key) {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int colon = line.indexOf(':');
                if (colon <= 0) continue;
                if (line.substring(0, colon).trim().equalsIgnoreCase(key)) return clean(line.substring(colon + 1));
            }
        } catch (IOException | SecurityException ignored) { }
        return "";
    }

    private static boolean isGenericCpuInfo(String value) {
        String v = value.toLowerCase(Locale.US);
        return v.equals("qcom") || v.equals("qualcomm") || v.equals("mtk") || v.equals("mediatek")
                || v.equals("exynos") || v.equals("unknown") || v.equals("armv8") || v.equals("armv8l");
    }

    private static boolean isUnknown(String value) { return value.equalsIgnoreCase("unknown") || value.equalsIgnoreCase("unsupported"); }
    private static String clean(String value) { return value == null ? "" : value.trim(); }

    private static String formatFrequency(long hz) {
        if (hz >= 1_000_000_000L) return String.format(Locale.US, "%.2f GHz", hz / 1_000_000_000.0);
        if (hz >= 1_000_000L) return String.format(Locale.US, "%.0f MHz", hz / 1_000_000.0);
        return String.format(Locale.US, "%.0f kHz", hz / 1_000.0);
    }

    private static double readSingleNumber(String path) {
        String text = readText(path);
        if (text == null) return Double.NaN;
        String normalized = text.trim().replace("%", "");
        if (normalized.contains(" ")) return Double.NaN;
        try { return Double.parseDouble(normalized); }
        catch (NumberFormatException ignored) { return Double.NaN; }
    }

    private static long readLong(String path) {
        String value = readText(path);
        if (value == null) return -1L;
        try { return Long.parseLong(value.trim()); }
        catch (NumberFormatException ignored) { return -1L; }
    }

    private static String readText(String path) {
        File file = new File(path);
        if (!file.canRead()) return null;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) { return reader.readLine(); }
        catch (IOException | SecurityException ignored) { return null; }
    }
}
