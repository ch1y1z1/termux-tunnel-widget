package io.github.ch1y1z1.termuxtunnelwidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public class TunnelWidgetCompactProvider extends AppWidgetProvider {

    private static final long AUTO_REFRESH_COOLDOWN_MS = 60_000L;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        WidgetUpdater.refreshAll(context);
        TunnelState state = TunnelState.load(context);
        if (System.currentTimeMillis() - state.lastCheckMs > AUTO_REFRESH_COOLDOWN_MS
                && TermuxBridge.hasRunCommandPermission(context)) {
            TermuxBridge.dispatch(context, "status");
        }
    }
}
