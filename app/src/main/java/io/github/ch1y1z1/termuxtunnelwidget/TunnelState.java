package io.github.ch1y1z1.termuxtunnelwidget;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class TunnelState {

    public enum Status {
        ON,
        OFF,
        NO_ADB,
        BUSY,
        ERROR,
        UNKNOWN
    }

    public static final String PREFS_NAME = "tunnel_widget_prefs";
    public static final String DEFAULT_SCRIPT_PATH =
            "/data/data/com.termux/files/home/.local/bin/adb-tunnel-ctl";
    public static final String DEFAULT_TITLE = "ADB 隧道";
    public static final String DEFAULT_ROUTE_HINT = ":5555 → :15555";

    private static final String KEY_TITLE = "cfg_title";
    private static final String KEY_ROUTE_HINT = "cfg_route_hint";
    private static final String KEY_SCRIPT_PATH = "cfg_script_path";

    private static final String KEY_STATUS = "state_status";
    private static final String KEY_DETAIL = "state_detail";
    private static final String KEY_PID = "state_pid";
    private static final String KEY_UPDATED_AT = "state_updated_at";
    private static final String KEY_LAST_CHECK_MS = "state_last_check_ms";

    public final Status status;
    public final String detail;
    public final String pid;
    public final String updatedAt;
    public final long lastCheckMs;

    public TunnelState(Status status, String detail, String pid, String updatedAt, long lastCheckMs) {
        this.status = status;
        this.detail = detail != null ? detail : "";
        this.pid = pid != null ? pid : "";
        this.updatedAt = updatedAt != null ? updatedAt : "";
        this.lastCheckMs = lastCheckMs;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getTitle(Context ctx) {
        String val = prefs(ctx).getString(KEY_TITLE, DEFAULT_TITLE);
        return (val == null || val.trim().isEmpty()) ? DEFAULT_TITLE : val.trim();
    }

    public static String getRouteHint(Context ctx) {
        String val = prefs(ctx).getString(KEY_ROUTE_HINT, DEFAULT_ROUTE_HINT);
        return (val == null || val.trim().isEmpty()) ? DEFAULT_ROUTE_HINT : val.trim();
    }

    public static String getScriptPath(Context ctx) {
        String val = prefs(ctx).getString(KEY_SCRIPT_PATH, DEFAULT_SCRIPT_PATH);
        return (val == null || val.trim().isEmpty()) ? DEFAULT_SCRIPT_PATH : val.trim();
    }

    public static void saveConfig(Context ctx, String title, String routeHint, String scriptPath) {
        prefs(ctx).edit()
                .putString(KEY_TITLE, title != null && !title.trim().isEmpty() ? title.trim() : DEFAULT_TITLE)
                .putString(KEY_ROUTE_HINT, routeHint != null && !routeHint.trim().isEmpty() ? routeHint.trim() : DEFAULT_ROUTE_HINT)
                .putString(KEY_SCRIPT_PATH, scriptPath != null && !scriptPath.trim().isEmpty() ? scriptPath.trim() : DEFAULT_SCRIPT_PATH)
                .apply();
    }

    public static TunnelState load(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        String raw = sp.getString(KEY_STATUS, Status.UNKNOWN.name());
        Status st;
        try {
            st = Status.valueOf(raw);
        } catch (IllegalArgumentException e) {
            st = Status.UNKNOWN;
        }
        return new TunnelState(
                st,
                sp.getString(KEY_DETAIL, ""),
                sp.getString(KEY_PID, ""),
                sp.getString(KEY_UPDATED_AT, ""),
                sp.getLong(KEY_LAST_CHECK_MS, 0L)
        );
    }

    public static void save(Context ctx, Status status, String detail, String pid, boolean stampTime) {
        long now = System.currentTimeMillis();
        SharedPreferences.Editor ed = prefs(ctx).edit()
                .putString(KEY_STATUS, status.name())
                .putString(KEY_DETAIL, detail != null ? detail : "")
                .putString(KEY_PID, pid != null ? pid : "");
        if (stampTime) {
            ed.putString(KEY_UPDATED_AT, formatNow());
            ed.putLong(KEY_LAST_CHECK_MS, now);
        }
        ed.apply();
    }

    public static String formatNow() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }

    /**
     * Parses structured stdout emitted by the Termux control script:
     * Example: STATE=ON;ADB5555=UP;PID=12345;DETAIL=:5555 -> :15555
     */
    public static TunnelState parseScriptOutput(String stdout, String stderr, int exitCode, int err, String errmsg) {
        String nowStr = formatNow();
        long nowMs = System.currentTimeMillis();

        // In Termux ResultData, Errno.ERRNO_SUCCESS is -1; values > -1 indicate plugin/execution error.
        if (err > -1 || (errmsg != null && !errmsg.trim().isEmpty())) {
            String msg = (errmsg != null && !errmsg.trim().isEmpty()) ? errmsg.trim() : ("Termux err=" + err);
            if (msg.contains("allow-external-apps")) {
                msg = "请在 Termux 开启 allow-external-apps=true";
            } else if (msg.contains("not found") || msg.contains("No such file")) {
                msg = "未找到控制脚本，请检查路径";
            }
            return new TunnelState(Status.ERROR, firstLine(msg), "", nowStr, nowMs);
        }

        String trimmed = stdout != null ? stdout.trim() : "";
        if (trimmed.isEmpty()) {
            if (exitCode == 0) {
                return new TunnelState(Status.UNKNOWN, "脚本无输出", "", nowStr, nowMs);
            }
            String errLine = stderr != null ? stderr.trim() : "";
            return new TunnelState(
                    Status.ERROR,
                    !errLine.isEmpty() ? firstLine(errLine) : ("退出码 " + exitCode),
                    "",
                    nowStr,
                    nowMs
            );
        }

        String stateVal = null;
        String adbVal = null;
        String pidVal = "";
        String detailVal = "";

        String lastLine = lastNonEmptyLine(trimmed);
        String[] parts = lastLine.split(";");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String k = part.substring(0, eq).trim().toUpperCase(Locale.ROOT);
            String v = part.substring(eq + 1).trim();
            switch (k) {
                case "STATE":
                    stateVal = v.toUpperCase(Locale.ROOT);
                    break;
                case "ADB5555":
                    adbVal = v.toUpperCase(Locale.ROOT);
                    break;
                case "PID":
                    pidVal = v;
                    break;
                case "DETAIL":
                    detailVal = v;
                    break;
                default:
                    break;
            }
        }

        Status parsed;
        if ("ON".equals(stateVal)) {
            parsed = "DOWN".equals(adbVal) ? Status.NO_ADB : Status.ON;
        } else if ("NO_ADB".equals(stateVal)) {
            parsed = Status.NO_ADB;
        } else if ("OFF".equals(stateVal)) {
            parsed = Status.OFF;
        } else if ("ERROR".equals(stateVal)) {
            parsed = Status.ERROR;
        } else if (exitCode != 0) {
            parsed = Status.ERROR;
            if (detailVal.isEmpty()) detailVal = firstLine(trimmed);
        } else {
            parsed = Status.UNKNOWN;
            if (detailVal.isEmpty()) detailVal = firstLine(trimmed);
        }

        return new TunnelState(parsed, detailVal, pidVal, nowStr, nowMs);
    }

    private static String firstLine(String s) {
        int idx = s.indexOf('\n');
        String line = idx >= 0 ? s.substring(0, idx) : s;
        return line.length() > 48 ? line.substring(0, 48) + "…" : line;
    }

    private static String lastNonEmptyLine(String s) {
        String[] lines = s.split("\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            if (!lines[i].trim().isEmpty()) {
                return lines[i].trim();
            }
        }
        return s;
    }
}
