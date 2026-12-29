package com.liskovsoft.smartyoutubetv2.mobile.notifications;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import androidx.core.app.NotificationCompat;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SplashPresenter;
import com.liskovsoft.smartyoutubetv2.mobile.settings.MobileNotificationPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity;

import java.util.ArrayList;
import java.util.List;

/** Posts one upload notification in the Android tray across all subscription polls. */
public final class UploadNotifier {
    private static final String CHANNEL_ID = "uploads";
    private static final String LEGACY_GROUP_KEY = "com.liskovsoft.smartyoutubetv2.mobile.UPLOADS";
    private static final String DIGEST_TAG = "upload_digest";
    private static final int DIGEST_ID = 1;
    private static final String EXTRA_UPLOAD_COUNT = "upload_count";
    private static final String EXTRA_UPLOAD_PREVIEW = "upload_preview";
    private static final int MAX_PREVIEW_LINES = 5;

    private UploadNotifier() {}

    public static synchronized void notifyNewUploads(Context context, List<MediaItem> newItems) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || newItems.isEmpty() || !MobileNotificationPrefs.isEnabled(context)) {
            return;
        }

        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.mobile_notifications_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT));

        NotificationCompat.Builder digest = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true);
        Intent intent = new Intent(context, SplashActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        Bundle previousDigest = getActiveDigest(manager);
        int count = previousDigest.getInt(EXTRA_UPLOAD_COUNT) + newItems.size();
        ArrayList<CharSequence> lines = previewLines(newItems, previousDigest, context);
        if (count == 1) {
            MediaItem item = newItems.get(0);
            digest.setContentTitle(title(context, item)).setContentText(channel(item));
            intent.setAction(Intent.ACTION_VIEW)
                    .setData(Uri.parse("https://www.youtube.com/watch").buildUpon()
                            .appendQueryParameter("v", item.getVideoId()).build());
        } else {
            NotificationCompat.InboxStyle preview = new NotificationCompat.InboxStyle();
            for (CharSequence line : lines) {
                preview.addLine(line);
            }
            String summary = context.getResources().getQuantityString(R.plurals.mobile_uploads_summary_text, count, count);
            digest.setContentTitle(context.getString(R.string.mobile_uploads_summary_title))
                    .setContentText(summary)
                    .setStyle(preview.setSummaryText(summary));
            intent.setAction(SplashPresenter.ACTION_SHOW_UPLOADS);
        }

        Bundle details = new Bundle();
        details.putInt(EXTRA_UPLOAD_COUNT, count);
        details.putCharSequenceArrayList(EXTRA_UPLOAD_PREVIEW, lines);
        digest.addExtras(details);
        digest.setContentIntent(PendingIntent.getActivity(context, DIGEST_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        try {
            manager.notify(DIGEST_TAG, DIGEST_ID, digest.build());
        } catch (SecurityException e) {
            // Android may revoke POST_NOTIFICATIONS while a poll is running.
        }
    }

    private static Bundle getActiveDigest(NotificationManager manager) {
        for (StatusBarNotification active : manager.getActiveNotifications()) {
            if (active.getId() == DIGEST_ID && DIGEST_TAG.equals(active.getTag())) {
                return active.getNotification().extras;
            }
        }
        return Bundle.EMPTY;
    }

    private static ArrayList<CharSequence> previewLines(List<MediaItem> newItems, Bundle previousDigest, Context context) {
        ArrayList<CharSequence> lines = new ArrayList<>();
        for (int i = 0; i < Math.min(newItems.size(), MAX_PREVIEW_LINES); i++) {
            MediaItem item = newItems.get(i);
            String title = title(context, item);
            CharSequence channel = channel(item);
            lines.add(TextUtils.isEmpty(channel) ? title : title + " — " + channel);
        }

        List<CharSequence> previousLines = previousDigest.getCharSequenceArrayList(EXTRA_UPLOAD_PREVIEW);
        if (previousLines != null) {
            int remaining = Math.min(MAX_PREVIEW_LINES - lines.size(), previousLines.size());
            lines.addAll(previousLines.subList(0, remaining));
        }
        return lines;
    }

    /** Removes notifications posted by older versions that used one tray entry per video. */
    public static void clearLegacyUploads(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        for (StatusBarNotification active : manager.getActiveNotifications()) {
            if (CHANNEL_ID.equals(active.getNotification().getChannelId())
                    && LEGACY_GROUP_KEY.equals(active.getNotification().getGroup())) {
                manager.cancel(active.getTag(), active.getId());
            }
        }
    }

    public static synchronized void clearUploads(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(DIGEST_TAG, DIGEST_ID);
        }
        clearLegacyUploads(context);
    }

    private static String title(Context context, MediaItem item) {
        return TextUtils.isEmpty(item.getTitle())
                ? context.getString(R.string.mobile_uploads_new_video) : item.getTitle();
    }

    private static CharSequence channel(MediaItem item) {
        return item.getSecondTitle() != null ? item.getSecondTitle() : item.getAuthor();
    }
}
