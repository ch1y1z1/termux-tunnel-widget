package io.github.ch1y1z1.termuxtunnelwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public final class WidgetUpdater {

    private WidgetUpdater() {}

    public static void refreshAll(Context ctx) {
        Context appCtx = ctx.getApplicationContext();
        AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
        TunnelState state = TunnelState.load(appCtx);

        int[] compactIds = mgr.getAppWidgetIds(new ComponentName(appCtx, TunnelWidgetCompactProvider.class));
        if (compactIds != null && compactIds.length > 0) {
            RemoteViews compactViews = buildCompactViews(appCtx, state);
            mgr.updateAppWidget(compactIds, compactViews);
        }

        int[] detailIds = mgr.getAppWidgetIds(new ComponentName(appCtx, TunnelWidgetDetailProvider.class));
        if (detailIds != null && detailIds.length > 0) {
            RemoteViews detailViews = buildDetailViews(appCtx, state);
            mgr.updateAppWidget(detailIds, detailViews);
        }
    }

    private static RemoteViews buildCompactViews(Context ctx, TunnelState state) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_compact);
        String title = TunnelState.getTitle(ctx);
        String routeHint = TunnelState.getRouteHint(ctx);

        rv.setTextViewText(R.id.widget_title, title);
        rv.setImageViewResource(R.id.status_dot, dotFor(state.status));

        String subtitle;
        switch (state.status) {
            case ON:
                subtitle = "运行中 · " + (state.detail.isEmpty() ? routeHint : state.detail);
                break;
            case NO_ADB:
                subtitle = "ADB 未激活 · 点恢复";
                break;
            case BUSY:
                subtitle = state.detail.isEmpty() ? "检测中..." : state.detail;
                break;
            case ERROR:
                subtitle = state.detail.isEmpty() ? "运行异常，点击重试" : state.detail;
                break;
            case OFF:
                subtitle = state.updatedAt.isEmpty() ? "已停止" : ("已停止 · " + state.updatedAt);
                break;
            default:
                subtitle = "点击刷新实时状态";
                break;
        }
        rv.setTextViewText(R.id.widget_subtitle, subtitle);

        if (state.status == TunnelState.Status.NO_ADB) {
            rv.setInt(R.id.btn_toggle, "setBackgroundResource", R.drawable.bg_btn_restore);
            rv.setTextColor(R.id.btn_toggle, ctx.getColor(R.color.btn_restore_text));
            rv.setTextViewText(R.id.btn_toggle, "恢复");
            rv.setOnClickPendingIntent(R.id.btn_toggle, openRecoveryPendingIntent(ctx, 111));
        } else {
            boolean isActive = (state.status == TunnelState.Status.ON);
            rv.setInt(R.id.btn_toggle, "setBackgroundResource",
                    isActive ? R.drawable.bg_btn_stop : R.drawable.bg_btn_start);
            rv.setTextColor(R.id.btn_toggle,
                    ctx.getColor(isActive ? R.color.btn_stop_text : R.color.btn_start_text));
            rv.setTextViewText(R.id.btn_toggle,
                    state.status == TunnelState.Status.BUSY ? "..." : (isActive ? "关闭" : "开启"));
            rv.setOnClickPendingIntent(R.id.btn_toggle, actionPendingIntent(ctx, TunnelActionReceiver.ACTION_TOGGLE, 101));
        }
        rv.setOnClickPendingIntent(R.id.compact_info_area, actionPendingIntent(ctx, TunnelActionReceiver.ACTION_REFRESH, 102));
        return rv;
    }

    private static RemoteViews buildDetailViews(Context ctx, TunnelState state) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_detail);
        String title = TunnelState.getTitle(ctx);
        String routeHint = TunnelState.getRouteHint(ctx);

        rv.setTextViewText(R.id.widget_title, title);
        rv.setImageViewResource(R.id.status_dot, dotFor(state.status));
        rv.setInt(R.id.status_pill, "setBackgroundResource", pillBgFor(state.status));
        rv.setTextColor(R.id.status_badge_text, ctx.getColor(pillTextColorFor(state.status)));
        rv.setTextViewText(R.id.status_badge_text, badgeLabelFor(state.status));

        String primaryLine;
        String secondaryLine;
        switch (state.status) {
            case ON:
                primaryLine = state.detail.isEmpty() ? routeHint : state.detail;
                secondaryLine = (!state.pid.isEmpty() ? ("PID " + state.pid + " · ") : "")
                        + (state.updatedAt.isEmpty() ? "实时在线" : ("更新于 " + state.updatedAt));
                break;
            case NO_ADB:
                primaryLine = "本机 ADB tcpip 未激活";
                secondaryLine = "点击「一键恢复」自动修复"
                        + (state.updatedAt.isEmpty() ? "" : (" · " + state.updatedAt));
                break;
            case BUSY:
                primaryLine = state.detail.isEmpty() ? "正在与 Termux 通信..." : state.detail;
                secondaryLine = routeHint;
                break;
            case ERROR:
                primaryLine = state.detail.isEmpty() ? "执行失败" : state.detail;
                secondaryLine = "点击标题打开设置排查";
                break;
            case OFF:
                primaryLine = routeHint;
                secondaryLine = state.updatedAt.isEmpty() ? "当前未运行" : ("已停止 · " + state.updatedAt);
                break;
            default:
                primaryLine = routeHint;
                secondaryLine = "点击右上角刷新状态";
                break;
        }
        rv.setTextViewText(R.id.detail_line_primary, primaryLine);
        rv.setTextViewText(R.id.detail_line_secondary, secondaryLine);

        if (state.status == TunnelState.Status.NO_ADB) {
            rv.setInt(R.id.btn_toggle, "setBackgroundResource", R.drawable.bg_btn_restore);
            rv.setTextColor(R.id.btn_toggle, ctx.getColor(R.color.btn_restore_text));
            rv.setTextViewText(R.id.btn_toggle, "一键恢复");
            rv.setOnClickPendingIntent(R.id.btn_toggle, openRecoveryPendingIntent(ctx, 211));
        } else {
            boolean isActive = (state.status == TunnelState.Status.ON);
            rv.setInt(R.id.btn_toggle, "setBackgroundResource",
                    isActive ? R.drawable.bg_btn_stop : R.drawable.bg_btn_start);
            rv.setTextColor(R.id.btn_toggle,
                    ctx.getColor(isActive ? R.color.btn_stop_text : R.color.btn_start_text));
            rv.setTextViewText(R.id.btn_toggle,
                    state.status == TunnelState.Status.BUSY ? "处理中..." : (isActive ? "关闭隧道" : "开启隧道"));
            rv.setOnClickPendingIntent(R.id.btn_toggle, actionPendingIntent(ctx, TunnelActionReceiver.ACTION_TOGGLE, 201));
        }
        rv.setOnClickPendingIntent(R.id.btn_refresh, actionPendingIntent(ctx, TunnelActionReceiver.ACTION_REFRESH, 202));
        rv.setOnClickPendingIntent(R.id.detail_info_card, actionPendingIntent(ctx, TunnelActionReceiver.ACTION_REFRESH, 203));
        rv.setOnClickPendingIntent(R.id.header_settings_area, openMainPendingIntent(ctx, 204));
        return rv;
    }

    private static PendingIntent actionPendingIntent(Context ctx, String action, int reqCode) {
        Intent intent = new Intent(ctx, TunnelActionReceiver.class);
        intent.setAction(action);
        return PendingIntent.getBroadcast(
                ctx,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static PendingIntent openRecoveryPendingIntent(Context ctx, int reqCode) {
        Intent intent = new Intent(ctx, RecoveryActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                ctx,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static PendingIntent openMainPendingIntent(Context ctx, int reqCode) {
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                ctx,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    public static int dotFor(TunnelState.Status s) {
        switch (s) {
            case ON: return R.drawable.dot_on;
            case NO_ADB: return R.drawable.dot_warn;
            case BUSY: return R.drawable.dot_busy;
            case ERROR: return R.drawable.dot_err;
            default: return R.drawable.dot_off;
        }
    }

    public static int pillBgFor(TunnelState.Status s) {
        switch (s) {
            case ON: return R.drawable.bg_pill_on;
            case NO_ADB: return R.drawable.bg_pill_warn;
            case BUSY: return R.drawable.bg_pill_busy;
            case ERROR: return R.drawable.bg_pill_err;
            default: return R.drawable.bg_pill_off;
        }
    }

    public static int pillTextColorFor(TunnelState.Status s) {
        switch (s) {
            case ON: return R.color.status_on_text;
            case NO_ADB: return R.color.status_warn_text;
            case BUSY: return R.color.status_busy_text;
            case ERROR: return R.color.status_err_text;
            default: return R.color.status_off_text;
        }
    }

    public static String badgeLabelFor(TunnelState.Status s) {
        switch (s) {
            case ON: return "运行中";
            case NO_ADB: return "ADB 失效";
            case BUSY: return "检测中";
            case ERROR: return "异常";
            case OFF: return "已停止";
            default: return "未检测";
        }
    }
}
