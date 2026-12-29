package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

public final class RefreshRatePrefs {
    private static final String PREFS_NAME = "display_prefs";
    private static final String KEY_REFRESH_RATE = "refresh_rate";
    public static final float SYSTEM_DEFAULT = 0f;

    private RefreshRatePrefs() {
    }

    public static float getRate(Context context) {
        return prefs(context).getFloat(KEY_REFRESH_RATE, SYSTEM_DEFAULT);
    }

    public static void setRate(Context context, float refreshRate) {
        prefs(context).edit().putFloat(KEY_REFRESH_RATE, refreshRate).apply();
    }

    public static List<Float> getSupportedRates(Activity activity) {
        TreeSet<Float> rates = new TreeSet<>();
        rates.add(SYSTEM_DEFAULT);
        for (Display.Mode mode : getRefreshModes(activity)) {
            rates.add(mode.getRefreshRate());
        }
        return new ArrayList<>(rates);
    }

    public static boolean hasOverride(Activity activity) {
        return activity != null && findMode(activity, getRate(activity)) != null;
    }

    public static void apply(Activity activity) {
        Display.Mode mode = findMode(activity, getRate(activity));
        Window window = activity.getWindow();
        WindowManager.LayoutParams attrs = window.getAttributes();
        if (mode != null) {
            if (attrs.preferredDisplayModeId != mode.getModeId()
                    || attrs.preferredRefreshRate != mode.getRefreshRate()) {
                attrs.preferredDisplayModeId = mode.getModeId();
                attrs.preferredRefreshRate = mode.getRefreshRate();
                window.setAttributes(attrs);
            }
        } else if (attrs.preferredRefreshRate != SYSTEM_DEFAULT) {
            // Only clear requests owned by this setting. Playback AFR sets the mode ID alone.
            attrs.preferredDisplayModeId = 0;
            attrs.preferredRefreshRate = SYSTEM_DEFAULT;
            window.setAttributes(attrs);
        }
    }

    private static Display.Mode findMode(Activity activity, float rate) {
        if (rate == SYSTEM_DEFAULT) {
            return null;
        }
        for (Display.Mode mode : getRefreshModes(activity)) {
            if (mode.getRefreshRate() == rate) {
                return mode;
            }
        }
        return null;
    }

    private static List<Display.Mode> getRefreshModes(Activity activity) {
        Display display = activity.getWindowManager().getDefaultDisplay();
        Display.Mode current = display.getMode();
        List<Display.Mode> modes = new ArrayList<>();
        for (Display.Mode mode : display.getSupportedModes()) {
            if (mode.getPhysicalWidth() == current.getPhysicalWidth()
                    && mode.getPhysicalHeight() == current.getPhysicalHeight()) {
                modes.add(mode);
            }
        }
        return modes;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
