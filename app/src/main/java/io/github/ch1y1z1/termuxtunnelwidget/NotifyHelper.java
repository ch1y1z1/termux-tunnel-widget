package io.github.ch1y1z1.termuxtunnelwidget;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Best-effort completion / failure notifications for the restore flow.
 * Degrades silently when POST_NOTIFICATIONS is not granted.
 */
public final class NotifyHelper {

    private static final String CHANNEL_ID = "adb_restore";
    private static final int ID_SUCCESS = 4101;
    private static final int ID_FAILURE = 4102;

    private NotifyHelper() {}

    public static boolean canPost(Context ctx) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static NotificationManager mgr(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "ADB 恢复", NotificationManager.IMPORTANCE_HIGH));
        }
        return nm;
    }

    public static void notifySuccess(Context ctx, String detail) {
        if (!canPost(ctx)) return;
        NotificationManager nm = mgr(ctx);
        if (nm == null) return;
        nm.cancel(ID_FAILURE);
        android.app.Notification n = new android.app.Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tunnel_tile)
                .setContentTitle("ADB 已恢复")
                .setContentText(detail)
                .setAutoCancel(true)
                .setTimeoutAfter(8000)
                .build();
        nm.notify(ID_SUCCESS, n);
    }

    public static void notifyFailure(Context ctx, String detail) {
        if (!canPost(ctx)) return;
        NotificationManager nm = mgr(ctx);
        if (nm == null) return;
        Intent retry = new Intent(ctx, RecoveryActivity.class);
        retry.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 4103, retry,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification n = new android.app.Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tunnel_tile)
                .setContentTitle("ADB 恢复未完成")
                .setContentText(detail)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(ID_FAILURE, n);
    }
}
