package io.github.ch1y1z1.termuxtunnelwidget;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.concurrent.atomic.AtomicInteger;

public final class TermuxBridge {

    public static final String TERMUX_PACKAGE = "com.termux";
    public static final String RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService";
    public static final String ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND";
    public static final String PERMISSION_RUN_COMMAND = "com.termux.permission.RUN_COMMAND";

    public static final String EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH";
    public static final String EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS";
    public static final String EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND";
    public static final String EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT";

    public static final String ACTION_LOCAL_STATE_UPDATED =
            "io.github.ch1y1z1.termuxtunnelwidget.STATE_UPDATED";
    public static final String ACTION_RUN_RESULT =
            "io.github.ch1y1z1.termuxtunnelwidget.RUN_RESULT";

    private static final AtomicInteger REQ_SEQ = new AtomicInteger(1000);

    private TermuxBridge() {}

    public static boolean isTermuxInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(TERMUX_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static boolean hasRunCommandPermission(Context ctx) {
        return ctx.checkSelfPermission(PERMISSION_RUN_COMMAND) == PackageManager.PERMISSION_GRANTED;
    }

    /** Dispatch a single action argument to the configured control script. */
    public static void dispatch(Context ctx, String action) {
        String busyHint;
        if ("start".equals(action)) {
            busyHint = "正在开启...";
        } else if ("stop".equals(action)) {
            busyHint = "正在关闭...";
        } else if ("toggle".equals(action)) {
            busyHint = "正在切换...";
        } else if ("probe".equals(action) || "restore".equals(action)) {
            busyHint = "正在恢复 ADB...";
        } else {
            busyHint = "检测状态中...";
        }
        dispatchRaw(ctx, TunnelState.getScriptPath(ctx), new String[]{action}, busyHint, null);
    }

    /** Dispatch custom arguments to the configured control script. */
    public static void dispatchArgs(Context ctx, String busyLabel, String[] args) {
        dispatchRaw(ctx, TunnelState.getScriptPath(ctx), args, busyLabel, null);
    }

    /**
     * Execute an arbitrary program in the Termux context with a result callback.
     * The token round-trips into the ACTION_RUN_RESULT broadcast so callers can
     * distinguish their own results.
     */
    public static void dispatchRaw(Context ctx, String path, String[] args, String busyHint, String token) {
        Context appCtx = ctx.getApplicationContext();

        if (!isTermuxInstalled(appCtx)) {
            TunnelState.save(appCtx, TunnelState.Status.ERROR, "未安装 Termux", "", true);
            notifyAllSurfaces(appCtx);
            return;
        }

        if (!hasRunCommandPermission(appCtx)) {
            TunnelState.save(appCtx, TunnelState.Status.ERROR, "需授予 Termux 执行权限", "", true);
            notifyAllSurfaces(appCtx);
            return;
        }

        boolean silentInternal = ScriptDeployer.DEPLOY_TOKEN.equals(token) || "probe".equals(token);
        if (!silentInternal) {
            TunnelState.save(appCtx, TunnelState.Status.BUSY,
                    busyHint != null ? busyHint : "处理中...", "", false);
            notifyAllSurfaces(appCtx);
        }

        Intent callbackIntent = new Intent(appCtx, TunnelResultReceiver.class);
        callbackIntent.setAction(TunnelResultReceiver.ACTION_TERMUX_RESULT);
        if (token != null) {
            callbackIntent.putExtra("token", token);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                appCtx,
                REQ_SEQ.incrementAndGet(),
                callbackIntent,
                flags
        );

        Intent runIntent = new Intent(ACTION_RUN_COMMAND);
        runIntent.setClassName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE);
        runIntent.putExtra(EXTRA_COMMAND_PATH, path);
        runIntent.putExtra(EXTRA_ARGUMENTS, args);
        runIntent.putExtra(EXTRA_BACKGROUND, true);
        runIntent.putExtra(EXTRA_PENDING_INTENT, pendingIntent);

        try {
            appCtx.startForegroundService(runIntent);
        } catch (SecurityException se) {
            TunnelState.save(appCtx, TunnelState.Status.ERROR, "权限被拒，请在 App 内重新授权", "", true);
            notifyAllSurfaces(appCtx);
        } catch (Exception e) {
            try {
                appCtx.startService(runIntent);
            } catch (Exception e2) {
                String msg = e2.getMessage() != null ? e2.getMessage() : e2.getClass().getSimpleName();
                TunnelState.save(appCtx, TunnelState.Status.ERROR, "无法拉起 Termux：" + msg, "", true);
                notifyAllSurfaces(appCtx);
            }
        }
    }

    public static void notifyAllSurfaces(Context ctx) {
        Context appCtx = ctx.getApplicationContext();
        WidgetUpdater.refreshAll(appCtx);
        TunnelTileService.requestSync(appCtx);
        Intent local = new Intent(ACTION_LOCAL_STATE_UPDATED);
        local.setPackage(appCtx.getPackageName());
        appCtx.sendBroadcast(local);
    }
}
