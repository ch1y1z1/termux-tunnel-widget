package io.github.ch1y1z1.termuxtunnelwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class TunnelActionReceiver extends BroadcastReceiver {

    public static final String ACTION_TOGGLE =
            "io.github.ch1y1z1.termuxtunnelwidget.ACTION_TOGGLE";
    public static final String ACTION_REFRESH =
            "io.github.ch1y1z1.termuxtunnelwidget.ACTION_REFRESH";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action)) {
            TermuxBridge.dispatch(context, "toggle");
        } else if (ACTION_REFRESH.equals(action)) {
            TermuxBridge.dispatch(context, "status");
        }
    }
}
