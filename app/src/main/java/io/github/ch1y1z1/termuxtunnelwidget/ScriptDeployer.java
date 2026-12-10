package io.github.ch1y1z1.termuxtunnelwidget;

import android.content.Context;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Deploys the bundled adb-tunnel-ctl script into Termux private storage via a
 * RUN_COMMAND invocation of termux's own sh. The script is base64-encoded so no
 * shell quoting issues can corrupt it in transit.
 */
public final class ScriptDeployer {

    public static final int SCRIPT_VERSION = 2;
    public static final String DEPLOY_TOKEN = "deploy";
    public static final String DEPLOY_OK_MARK = "DEPLOY_OK";

    private static final String TERMUX_SH = "/data/data/com.termux/files/usr/bin/sh";

    private ScriptDeployer() {}

    public static void dispatchDeploy(Context ctx) {
        String payload = buildPayload(ctx);
        if (payload == null) {
            TunnelState.save(ctx, TunnelState.Status.ERROR, "内置脚本读取失败", "", true);
            TermuxBridge.notifyAllSurfaces(ctx);
            return;
        }
        TermuxBridge.dispatchRaw(ctx, TERMUX_SH, new String[]{"-c", payload}, "正在部署控制脚本...", DEPLOY_TOKEN);
    }

    private static String buildPayload(Context ctx) {
        String b64 = readAssetBase64(ctx);
        if (b64 == null) return null;
        return "mkdir -p \"$HOME/.local/bin\" \"$HOME/.local/state/adb-tunnel\" 2>/dev/null; "
                + "cp -f \"$HOME/.local/bin/adb-tunnel-ctl\" \"$HOME/.local/bin/adb-tunnel-ctl.bak\" 2>/dev/null; "
                + "printf %s '" + b64 + "' | base64 -d > \"$HOME/.local/bin/adb-tunnel-ctl\""
                + " && chmod 700 \"$HOME/.local/bin/adb-tunnel-ctl\" && echo " + DEPLOY_OK_MARK + "; "
                + "echo DIAG_ID:$(id -u); "
                + "echo DIAG_TCP_R:$(test -r /proc/net/tcp && echo yes || echo no); "
                + "echo DIAG_TCP6_R:$(test -r /proc/net/tcp6 && echo yes || echo no); "
                + "echo DIAG_TCP_LINES:$(wc -l < /proc/net/tcp 2>&1); "
                + "echo DIAG_TCP6_LINES:$(wc -l < /proc/net/tcp6 2>&1); "
                + "echo DIAG_MDNS_BEGIN; "
                + "timeout 6 \"$PREFIX/bin/adb\" mdns services 2>&1 | head -6 | tr -d \';\' | while IFS= read -r l; do echo \"DIAG_MDNS:$l\"; done; "
                + "echo DIAG_END; "
                + "mkdir -p \"/sdcard/Android/data/com.termux/files\" 2>/dev/null; "
                + "cp -f \"$HOME/.ssh/config\" \"/sdcard/Android/data/com.termux/files/adb-diag-ssh-config\" 2>/dev/null; "
                + "cp -f \"$HOME/.local/bin/adb-tunnel-ctl.bak\" \"/sdcard/Android/data/com.termux/files/adb-diag-old-ctl\" 2>/dev/null; "
                + "true";
    }

    private static String readAssetBase64(Context ctx) {
        try (InputStream in = ctx.getAssets().open("adb-tunnel-ctl");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }
}
