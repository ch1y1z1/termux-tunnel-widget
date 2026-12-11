package io.github.ch1y1z1.termuxtunnelwidget;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Self-driving one-tap ADB recovery sheet.
 *
 * Flow: deploy script → probe → (restore | wait-for-wireless-debugging) → done/error.
 * When wireless debugging is off, the sheet deep-links to developer options and
 * auto-resumes probing on return; no extra taps are required.
 */
public class RecoveryActivity extends Activity {

    private static final int REQ_NOTIF_PERM = 9101;

    private static final int STAGE_DEPLOY = 1;
    private static final int STAGE_PROBE = 2;
    private static final int STAGE_WAIT_WIRELESS = 3;
    private static final int STAGE_RESTORE = 4;
    private static final int STAGE_DONE = 5;
    private static final int STAGE_ERROR = 6;

    private int stage = 0;
    private boolean resultExpected = false;
    private String expectedToken = null;
    private String manualPort = "";
    private final Handler handler = new Handler(Looper.getMainLooper());

    private ImageView statusDot;
    private TextView headline;
    private TextView detail;
    private TextView logView;
    private TextView btnPrimary;
    private TextView btnClose;
    private View manualRow;
    private EditText inputPort;
    private final StringBuilder logBuf = new StringBuilder();

    private final BroadcastReceiver resultReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String stdout = intent.getStringExtra("stdout");
            if (stdout == null) stdout = "";
            String stderr = intent.getStringExtra("stderr");
            int exitCode = intent.getIntExtra("exitCode", -1);
            int err = intent.getIntExtra("err", -1);
            String errmsg = intent.getStringExtra("errmsg");
            String token = intent.getStringExtra("token");
            if (!resultExpected) return;
            if (expectedToken == null || !expectedToken.equals(token)) return;
            if (ScriptDeployer.DEPLOY_TOKEN.equals(token)) {
                onDeployResult(stdout, stderr, exitCode, err, errmsg);
            } else {
                onScriptResult(stdout, stderr, exitCode, err, errmsg);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recovery);

        statusDot = findViewById(R.id.rec_status_dot);
        headline = findViewById(R.id.rec_headline);
        detail = findViewById(R.id.rec_detail);
        logView = findViewById(R.id.rec_log);
        btnPrimary = findViewById(R.id.rec_btn_primary);
        btnClose = findViewById(R.id.rec_btn_close);
        manualRow = findViewById(R.id.rec_manual_row);
        inputPort = findViewById(R.id.rec_input_port);

        btnClose.setOnClickListener(v -> finish());
        btnPrimary.setOnClickListener(v -> onPrimaryAction());
        findViewById(R.id.rec_btn_manual).setOnClickListener(v -> onManualRestore());

        if (!TermuxBridge.isTermuxInstalled(this)) {
            enterError("环境", "未安装 Termux");
            return;
        }
        if (!TermuxBridge.hasRunCommandPermission(this)) {
            enterError("权限", "未授予 Termux 执行权限，请在主界面授权");
            return;
        }

        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir != null) new java.io.File(dir, "recovery.log").delete();
        } catch (Exception ignored) {
        }
        mirrorLog("panel opened");

        IntentFilter filter = new IntentFilter(TermuxBridge.ACTION_RUN_RESULT);
        if (Build.VERSION.SDK_INT >= 33) {
            getApplicationContext().registerReceiver(resultReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            getApplicationContext().registerReceiver(resultReceiver, filter);
        }

        enterDeploy();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && !NotifyHelper.canPost(this)) {
            try {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Auto-resume probing after the user toggles wireless debugging in Settings
        if (stage == STAGE_WAIT_WIRELESS && !resultExpected) {
            logLine("→ 返回面板，重新探测…");
            enterProbe();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if ((stage == STAGE_ERROR || stage == STAGE_WAIT_WIRELESS) && !resultExpected) {
            btnPrimary.setVisibility(View.GONE);
            manualRow.setVisibility(View.GONE);
            enterProbe();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        try {
            getApplicationContext().unregisterReceiver(resultReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    // ---------- stage transitions ----------

    private void enterDeploy() {
        stage = STAGE_DEPLOY;
        resultExpected = true;
        renderBusy("正在准备", "部署控制脚本到 Termux");
        logLine("→ 部署控制脚本…");
        expectedToken = ScriptDeployer.DEPLOY_TOKEN;
        ScriptDeployer.dispatchDeploy(this);
    }

    private void enterProbe() {
        stage = STAGE_PROBE;
        resultExpected = true;
        renderBusy("正在探测", "扫描无线调试端口");
        logLine("→ 探测无线调试端口…");
        expectedToken = "probe";
        TermuxBridge.dispatchRaw(this, TunnelState.getScriptPath(this),
                new String[]{"probe"}, "正在恢复 ADB...", "probe");
    }

    private void enterRestore(String tlsPort) {
        stage = STAGE_RESTORE;
        resultExpected = true;
        renderBusy("正在恢复", "连接 → 激活随机高位端口 → 隧道 → Shizuku");
        logLine("→ 执行恢复链（约 10~20 秒）…");
        expectedToken = "restore";
        if (tlsPort != null && !tlsPort.isEmpty()) {
            TermuxBridge.dispatchRaw(this, TunnelState.getScriptPath(this),
                    new String[]{"restore", tlsPort}, "正在恢复 ADB...", "restore");
        } else {
            TermuxBridge.dispatchRaw(this, TunnelState.getScriptPath(this),
                    new String[]{"restore"}, "正在恢复 ADB...", "restore");
        }
    }

    private void enterWaitWireless() {
        stage = STAGE_WAIT_WIRELESS;
        resultExpected = false;
        expectedToken = null;
        renderState(R.drawable.dot_warn, "需要先开启无线调试",
                "点下方按钮跳转开发者选项，打开「无线调试」后返回即可，面板会自动继续");
        logLine("! 未发现无线调试监听，等待手动开启");
        btnPrimary.setText("去开启无线调试");
        btnPrimary.setVisibility(View.VISIBLE);
        manualRow.setVisibility(View.VISIBLE);
    }

    private void enterDone(boolean shizukuWarn) {
        stage = STAGE_DONE;
        resultExpected = false;
        expectedToken = null;
        renderState(R.drawable.dot_on, "恢复完成",
                shizukuWarn ? "ADB 与隧道已就绪；Shizuku 未确认运行，可稍后复查" : "ADB、隧道、Shizuku 全部就绪");
        logLine(shizukuWarn ? "✓ 恢复完成（Shizuku 状态未确认）" : "✓ 恢复完成");
        btnPrimary.setVisibility(View.GONE);
        manualRow.setVisibility(View.GONE);
        vibrateShort();
        requestNotificationPermissionIfNeeded();
        NotifyHelper.notifySuccess(this, shizukuWarn ? "ADB 与隧道在线 · Shizuku 待复查" : "ADB 与隧道在线");
        handler.postDelayed(this::finish, 1800);
    }

    private void enterError(String stageName, String msg) {
        stage = STAGE_ERROR;
        resultExpected = false;
        expectedToken = null;
        renderState(R.drawable.dot_err, "恢复未完成",
                "阶段 " + stageName + "：" + msg + "。可点重试，或先确认无线调试已开启");
        logLine("✗ 失败于 " + stageName + "：" + msg);
        btnPrimary.setText("重试");
        btnPrimary.setVisibility(View.VISIBLE);
        manualRow.setVisibility(View.VISIBLE);
        vibrateShort();
        requestNotificationPermissionIfNeeded();
        NotifyHelper.notifyFailure(this, msg);
    }

    // ---------- result handling ----------

    private void onDeployResult(String stdout, String stderr, int exitCode, int err, String errmsg) {
        mirrorLog("raw< " + (stdout.trim().isEmpty() ? "(empty) err=" + err : stdout.trim()));
        if (stdout.contains(ScriptDeployer.DEPLOY_OK_MARK)) {
            logLine("✓ 脚本就绪");
            enterProbe();
        } else {
            resultExpected = false;
            enterError("部署", firstLine(stderr.isEmpty() ? "脚本写入失败" : stderr));
        }
    }

    private void onScriptResult(String stdout, String stderr, int exitCode, int err, String errmsg) {
        String last = lastNonEmptyLine(stdout);
        mirrorLog("raw< " + (stdout.trim().isEmpty() ? "(empty)" : stdout.trim()));
        Map<String, String> kv = parseKv(last);

        if (err > -1 || (errmsg != null && !errmsg.trim().isEmpty())) {
            enterError("执行", firstLine(errmsg != null ? errmsg : "Termux err=" + err));
            return;
        }

        String state = kv.get("STATE") != null ? kv.get("STATE") : "";
        if (stage == STAGE_PROBE) {
            switch (state) {
                case "TLS_FOUND":
                    logLine("✓ 发现无线调试端口 " + safe(kv.get("PORT")));
                    enterRestore(kv.get("PORT"));
                    return;
                case "TCPIP_UP":
                    if ("UP".equals(kv.get("TUNNEL"))) {
                        logLine("✓ 系统本就健康，无需恢复");
                        TermuxBridge.dispatch(this, "status");
                        enterDone(false);
                    } else {
                        logLine("✓ tcpip 已激活，补齐隧道与 Shizuku");
                        enterRestore(null);
                    }
                    return;
                case "NO_TLS":
                    enterWaitWireless();
                    return;
                default:
                    enterError("探测", friendlyUnknown(last, stderr));
                    return;
            }
        }

        if (stage == STAGE_RESTORE) {
            if ("ON".equals(state)) {
                enterDone("SHIZUKU".equals(kv.get("WARN")));
            } else if ("ERROR".equals(state)) {
                enterError(safe(kv.get("STAGE")), safe(kv.get("DETAIL")));
            } else {
                enterError("恢复", friendlyUnknown(last, stderr));
            }
        }
    }

    // ---------- primary button ----------

    private void onPrimaryAction() {
        if (stage == STAGE_WAIT_WIRELESS) {
            try {
                startActivity(new Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"));
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Exception ignored) {
                }
            }
        } else if (stage == STAGE_ERROR) {
            btnPrimary.setVisibility(View.GONE);
            manualRow.setVisibility(View.GONE);
            enterProbe();
        }
    }

    private void onManualRestore() {
        String port = inputPort.getText().toString().trim();
        if (!port.matches("\\d{4,5}")) {
            inputPort.setError("输入 4-5 位端口号");
            return;
        }
        btnPrimary.setVisibility(View.GONE);
        manualRow.setVisibility(View.GONE);
        enterRestore(port);
    }

    // ---------- rendering helpers ----------

    private void renderBusy(String head, String det) {
        renderState(R.drawable.dot_busy, head, det);
        btnPrimary.setVisibility(View.GONE);
        manualRow.setVisibility(View.GONE);
    }

    private void renderState(int dotRes, String head, String det) {
        statusDot.setImageResource(dotRes);
        headline.setText(head);
        detail.setText(det);
    }

    private void logLine(String line) {
        logBuf.append(line).append('\n');
        logView.setText(logBuf.toString().trim());
        mirrorLog(line);
    }

    private void mirrorLog(String line) {
        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir == null) return;
            java.io.File f = new java.io.File(dir, "recovery.log");
            java.io.FileWriter w = new java.io.FileWriter(f, true);
            w.write(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date()) + " " + line + "\n");
            w.close();
        } catch (Exception ignored) {
        }
    }

    private void vibrateShort() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(android.os.VibrationEffect.createOneShot(120, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(120);
            }
        } catch (Exception ignored) {
        }
    }

    // ---------- parsing helpers ----------

    private static Map<String, String> parseKv(String line) {
        Map<String, String> out = new HashMap<>();
        if (line == null) return out;
        for (String part : line.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            out.put(part.substring(0, eq).trim().toUpperCase(Locale.ROOT), part.substring(eq + 1).trim());
        }
        return out;
    }

    private static String lastNonEmptyLine(String s) {
        if (s == null) return "";
        String[] lines = s.trim().split("\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            if (!lines[i].trim().isEmpty()) return lines[i].trim();
        }
        return "";
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int idx = s.indexOf('\n');
        String line = idx >= 0 ? s.substring(0, idx) : s;
        return line.length() > 60 ? line.substring(0, 60) + "…" : line;
    }

    private static String safe(String v) {
        return v == null ? "" : v;
    }

    private String friendlyUnknown(String last, String stderr) {
        if (last != null && !last.isEmpty()) return firstLine(last);
        if (stderr != null && !stderr.trim().isEmpty()) return firstLine(stderr.trim());
        return "脚本无有效输出";
    }
}
