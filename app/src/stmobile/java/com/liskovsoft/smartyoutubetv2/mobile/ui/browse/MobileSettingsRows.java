package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.RefreshRatePrefs;
import com.liskovsoft.smartyoutubetv2.mobile.notifications.NotificationPollWorker;
import com.liskovsoft.smartyoutubetv2.mobile.stats.StatsDialogs;
import com.liskovsoft.smartyoutubetv2.mobile.stats.StatsReporter;
import com.liskovsoft.smartyoutubetv2.mobile.settings.MobileNotificationPrefs;
import com.liskovsoft.smartyoutubetv2.mobile.settings.MobilePlayerStylePrefs;
import com.liskovsoft.smartyoutubetv2.mobile.settings.MobileThemePrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * The phone Settings list: the phone-only rows plus upstream's settings entries. Shared by the
 * Settings screen ({@link MobileSettingsActivity}) and the Settings section fallback in
 * {@link MobileBrowseFragment}.
 */
final class MobileSettingsRows {
    private static final int REQ_POST_NOTIFICATIONS = 4712;
    private static volatile boolean sThemeChanged;

    private MobileSettingsRows() {
    }

    /** True once after the Theme row changed the theme: the caller should recreate() to pick it up. */
    static boolean consumeThemeChanged() {
        boolean changed = sThemeChanged;
        sThemeChanged = false;
        return changed;
    }

    /**
     * Prepend the phone-only rows (Theme, Player style, ...) to the upstream Settings list. Upstream's
     * ColorScheme picker is TV-only (all 8 schemes are dark variants) and isn't
     * surfaced in the stmobile UI, so this is a dedicated Day-Night toggle that
     * drives {@link MobileThemePrefs}.
     */
    static List<SettingsItem> build(Activity context, List<SettingsItem> upstreamItems) {
        List<SettingsItem> items = new ArrayList<>();
        if (context != null) {
            items.add(new SettingsItem(
                    context.getString(R.string.mobile_theme_title),
                    () -> showThemePicker(context),
                    R.drawable.settings_theme));
            items.add(new SettingsItem(
                    context.getString(R.string.mobile_refresh_rate_title),
                    () -> showRefreshRatePicker(context),
                    R.drawable.ic_modern_fullscreen));
            items.add(new SettingsItem(
                    context.getString(R.string.mobile_player_style_title),
                    () -> showPlayerStylePicker(context),
                    R.drawable.settings_player_style));
            items.add(new SettingsItem(
                    context.getString(R.string.mobile_swipe_gestures_title),
                    () -> showSwipeGesturesToggle(context),
                    R.drawable.settings_swipe_gestures));
            items.add(new SettingsItem(
                    context.getString(R.string.mobile_notifications_title),
                    () -> showNotificationsToggle(context),
                    R.drawable.settings_notifications));
            items.add(new SettingsItem(
                    context.getString(R.string.mobile_youtube_links_title),
                    () -> showYouTubeLinkSettings(context),
                    R.drawable.ic_modern_share));
            if (StatsReporter.isConfigured(context)) {
                items.add(new SettingsItem(
                        context.getString(R.string.mobile_stats_title),
                        () -> StatsDialogs.showSettingsPicker(context),
                        R.drawable.settings_stats));
            }
        }
        if (upstreamItems != null) {
            // Drop upstream's "About" row: it's the TV-oriented About panel (dead
            // "Check for updates", the meaningless ATV/Amazon "global search" bridge). The
            // phone build's own About screen in the drawer footer (MobileAboutActivity) is
            // the single About surface.
            String aboutTitle = context != null ? context.getString(R.string.settings_about) : null;
            for (SettingsItem item : upstreamItems) {
                if (aboutTitle != null && aboutTitle.equals(item.title)) {
                    continue;
                }
                items.add(item);
            }
        }
        return items;
    }

    private static void showYouTubeLinkSettings(Activity context) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_youtube_links_title)
                .setMessage(R.string.mobile_youtube_links_message)
                .setPositiveButton(R.string.mobile_youtube_links_open_settings,
                        (dialog, which) -> openYouTubeLinkSettings(context))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void openYouTubeLinkSettings(Activity context) {
        Uri packageUri = Uri.parse("package:" + context.getPackageName());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                context.startActivity(new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, packageUri));
                return;
            } catch (ActivityNotFoundException e) {
                // Some devices only expose the app details screen.
            }
        }
        try {
            context.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.mobile_youtube_links_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private static void showThemePicker(Activity context) {
        MobileThemePrefs.Mode[] modes = MobileThemePrefs.Mode.values();
        String[] labels = {
                context.getString(R.string.mobile_theme_option_system),
                context.getString(R.string.mobile_theme_option_light),
                context.getString(R.string.mobile_theme_option_dark),
        };
        MobileThemePrefs.Mode current = MobileThemePrefs.getMode(context);
        int checked = current.ordinal();
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_theme_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    if (modes[which] == current) {
                        dialog.dismiss();
                        return;
                    }
                    MobileThemePrefs.setMode(context, modes[which]);
                    dialog.dismiss();
                    // MotherActivity is a FragmentActivity (not AppCompatActivity), so
                    // setDefaultNightMode does not auto-recreate. MobileActivity reads
                    // the pref in attachBaseContext, so a manual recreate() pulls in the
                    // new uiMode override.
                    // Screens underneath (Home under the Settings screen) re-check this when they resume.
                    sThemeChanged = true;
                    context.recreate();
                })
                .show();
    }

    private static void showRefreshRatePicker(Activity context) {
        List<Float> rates = RefreshRatePrefs.getSupportedRates(context);
        NumberFormat formatter = NumberFormat.getNumberInstance(LocaleUtility.getCurrentLocale(context));
        formatter.setMaximumFractionDigits(2);

        String[] labels = new String[rates.size()];
        labels[0] = context.getString(R.string.mobile_refresh_rate_default);
        for (int i = 1; i < rates.size(); i++) {
            labels[i] = context.getString(R.string.mobile_refresh_rate_hz, formatter.format(rates.get(i)));
        }
        int checked = Math.max(0, rates.indexOf(RefreshRatePrefs.getRate(context)));
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_refresh_rate_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    RefreshRatePrefs.setRate(context, rates.get(which));
                    RefreshRatePrefs.apply(context);
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * Phone-only "Player style" picker (#46): Classic / Modern / Tap to pause. Drives
     * {@link MobilePlayerStylePrefs}; the player reads it each time it resumes.
     */
    private static void showPlayerStylePicker(Activity context) {
        MobilePlayerStylePrefs.Style[] styles = MobilePlayerStylePrefs.Style.values();
        String[] labels = {
                context.getString(R.string.mobile_player_style_classic),
                context.getString(R.string.mobile_player_style_modern),
                context.getString(R.string.mobile_player_style_tap_to_pause),
        };
        int checked = MobilePlayerStylePrefs.getStyle(context).ordinal();
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_player_style_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    MobilePlayerStylePrefs.setStyle(context, styles[which]);
                    dialog.dismiss();
                })
                .show();
    }

    /** Phone-only "Swipe gestures" on / volume only / off (#48, #47); the player reads it when it resumes. */
    private static void showSwipeGesturesToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_swipe_gestures_on),
                context.getString(R.string.mobile_swipe_gestures_volume_only),
                context.getString(R.string.mobile_swipe_gestures_off),
        };
        int checked = !MobilePlayerStylePrefs.isSwipeGesturesEnabled(context) ? 2
                : MobilePlayerStylePrefs.isBrightnessSwipeEnabled(context) ? 0 : 1;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_swipe_gestures_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    MobilePlayerStylePrefs.setSwipeGesturesEnabled(context, which != 2);
                    if (which != 2) {
                        MobilePlayerStylePrefs.setBrightnessSwipeEnabled(context, which == 0);
                    }
                    dialog.dismiss();
                })
                .show();
    }

    /**
     * Phone-only "Upload notifications" on/off toggle (Part 2 — push). Drives
     * {@link MobileNotificationPrefs} and (re)schedules {@link NotificationPollWorker}. On enable,
     * asks for the Android 13+ POST_NOTIFICATIONS permission via the host activity.
     */
    private static void showNotificationsToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_notifications_option_off),
                context.getString(R.string.mobile_notifications_option_on),
        };
        boolean enabled = MobileNotificationPrefs.isEnabled(context);
        int checked = enabled ? 1 : 0;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_notifications_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    boolean turnOn = which == 1;
                    dialog.dismiss();
                    if (turnOn == enabled) {
                        return;
                    }
                    MobileNotificationPrefs.setEnabled(context, turnOn);
                    MobileNotificationPrefs.setPrompted(context); // chose here; never prompt on launch
                    NotificationPollWorker.schedule(context);
                    if (turnOn) {
                        requestPostNotificationsPermission(context);
                    }
                })
                .show();
    }

    /** Best-effort Android 13+ POST_NOTIFICATIONS request; posting silently no-ops without it. */
    private static void requestPostNotificationsPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(activity,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    activity, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
        }
    }
}
