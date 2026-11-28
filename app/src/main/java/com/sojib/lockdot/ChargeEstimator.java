package com.sojib.lockdot;

import android.content.Context;
import android.os.BatteryManager;

/** Estimates charging time only from values exposed by Android's battery fuel gauge. */
public final class ChargeEstimator {
    private static final long MAX_ETA_MS = 72L * 60L * 60L * 1000L;
    private static final long MIN_NEXT_PERCENT_MS = 5_000L;
    private static final long MAX_NEXT_PERCENT_MS = 60L * 60L * 1000L;

    private ChargeEstimator() {
    }

    public static final class Estimate {
        public final long timeToFullMillis;
        public final long timeToNextPercentMillis;
        public final String source;

        private Estimate(long fullMillis, long nextPercentMillis, String sourceText) {
            timeToFullMillis = fullMillis;
            timeToNextPercentMillis = nextPercentMillis;
            source = sourceText;
        }
    }

    public static Estimate read(Context context, DeviceInfo.BatteryData battery) {
        long eta = battery.timeToFullMillis;
        String source = eta >= 0 ? "Android system estimate" : "Not available";
        long nextPercent = -1L;

        if (!battery.charging || battery.level <= 0 || battery.level >= 100) {
            return new Estimate(eta, nextPercent, source);
        }

        BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (manager == null) return new Estimate(eta, nextPercent, source);

        long chargeCounter = safeProperty(manager, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        long averageCurrent = safeProperty(manager, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
        long instantCurrent = safeProperty(manager, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        long chargingCurrent = averageCurrent > 0 ? averageCurrent : instantCurrent;

        if (chargeCounter <= 0 || chargingCurrent <= 0) {
            return new Estimate(eta, nextPercent, source);
        }

        // CHARGE_COUNTER is the remaining capacity in microampere-hours.
        // Estimate full capacity from the current percentage; this is approximate.
        double estimatedFullCapacity = chargeCounter * 100.0 / battery.level;
        if (estimatedFullCapacity < 500_000.0 || estimatedFullCapacity > 20_000_000.0) {
            return new Estimate(eta, nextPercent, source);
        }

        double onePercentCapacity = estimatedFullCapacity / 100.0;
        double onePercentMs = onePercentCapacity / chargingCurrent * 3_600_000.0;
        if (onePercentMs >= MIN_NEXT_PERCENT_MS && onePercentMs <= MAX_NEXT_PERCENT_MS) {
            nextPercent = Math.round(onePercentMs);
        }

        if (eta < 0) {
            double remainingCapacity = Math.max(0.0, estimatedFullCapacity - chargeCounter);
            double fallbackEta = remainingCapacity / chargingCurrent * 3_600_000.0;
            if (fallbackEta >= 0.0 && fallbackEta <= MAX_ETA_MS) {
                eta = Math.round(fallbackEta);
                source = averageCurrent > 0
                        ? "Fuel gauge + average current estimate"
                        : "Fuel gauge + current sensor estimate";
            }
        }

        if (nextPercent >= 0 && eta >= 0 && "Android system estimate".equals(source)) {
            source = "Android ETA + fuel-gauge 1% estimate";
        } else if (nextPercent >= 0 && "Not available".equals(source)) {
            source = averageCurrent > 0
                    ? "Fuel gauge + average current estimate"
                    : "Fuel gauge + current sensor estimate";
        }

        return new Estimate(eta, nextPercent, source);
    }

    private static long safeProperty(BatteryManager manager, int property) {
        try {
            return manager.getLongProperty(property);
        } catch (RuntimeException ignored) {
            return Long.MIN_VALUE;
        }
    }

    public static String formatDuration(long millis) {
        if (millis < 0) return "Not available";
        long seconds = Math.max(0L, (millis + 999L) / 1_000L);
        if (seconds < 60L) return "About " + Math.max(1L, seconds) + " sec";

        long minutes = (seconds + 59L) / 60L;
        long hours = minutes / 60L;
        long remainingMinutes = minutes % 60L;
        if (hours > 0) {
            return remainingMinutes == 0
                    ? "About " + hours + "h"
                    : "About " + hours + "h " + remainingMinutes + "m";
        }
        return "About " + minutes + " min";
    }
}
