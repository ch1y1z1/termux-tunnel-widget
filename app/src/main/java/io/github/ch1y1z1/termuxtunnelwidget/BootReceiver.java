package io.github.ch1y1z1.termuxtunnelwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Refreshes tunnel state once after boot so the widget shows the real
 * (usually adb-dead) state when the user first unlocks the device.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!TermuxBridge.isTermuxInstalled(context)) return;
        if (!TermuxBridge.hasRunCommandPermission(context)) return;
        TermuxBridge.dispatch(context, "status");
    }
}
