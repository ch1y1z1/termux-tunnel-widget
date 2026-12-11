package io.github.ch1y1z1.termuxtunnelwidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

public class TunnelResultReceiver extends BroadcastReceiver {

    public static final String ACTION_TERMUX_RESULT =
            "io.github.ch1y1z1.termuxtunnelwidget.TERMUX_RESULT";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        Bundle result = intent.getBundleExtra("result");
        if (result == null) {
            TunnelState.save(context, TunnelState.Status.ERROR, "未收到 Termux 回调结果", "", true);
            TermuxBridge.notifyAllSurfaces(context);
            return;
        }

        String stdout = result.getString("stdout", "");
        String stderr = result.getString("stderr", "");
        int exitCode = result.getInt("exitCode", -1);
        int err = result.getInt("err", -1);
        String errmsg = result.getString("errmsg", "");

        String token = intent.getStringExtra("token");
        boolean isDeploy = ScriptDeployer.DEPLOY_TOKEN.equals(token);
        boolean isProbe = "probe".equals(token);

        if (!isDeploy && !isProbe) {
            TunnelState parsed = TunnelState.parseScriptOutput(stdout, stderr, exitCode, err, errmsg);
            TunnelState.save(context, parsed.status, parsed.detail, parsed.pid, true);
            TermuxBridge.notifyAllSurfaces(context);
        }

        // Rebroadcast the raw result inside the app so the recovery sheet can
        // consume structured fields (TLSPORT/STAGE/WARN) that TunnelState drops.
        Intent local = new Intent(TermuxBridge.ACTION_RUN_RESULT);
        local.setPackage(context.getPackageName());
        local.putExtra("stdout", stdout);
        local.putExtra("stderr", stderr);
        local.putExtra("exitCode", exitCode);
        local.putExtra("err", err);
        local.putExtra("errmsg", errmsg != null ? errmsg : "");
        if (token != null) {
            local.putExtra("token", token);
        }
        context.sendBroadcast(local);
    }
}
