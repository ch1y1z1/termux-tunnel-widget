package io.github.ch1y1z1.termuxtunnelwidget;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_TERMUX_PERM = 9001;

    private LinearLayout statusPill;
    private ImageView statusDot;
    private TextView statusText;
    private TextView detailText;
    private TextView envTermuxText;
    private TextView envPermText;
    private TextView btnGrantPerm;
    private TextView btnMainStart;
    private EditText inputTitle;
    private EditText inputRouteHint;
    private EditText inputScriptPath;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            renderUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusPill = findViewById(R.id.main_status_pill);
        statusDot = findViewById(R.id.main_status_dot);
        statusText = findViewById(R.id.main_status_text);
        detailText = findViewById(R.id.main_detail_text);
        envTermuxText = findViewById(R.id.env_termux_status);
        envPermText = findViewById(R.id.env_perm_status);
        btnGrantPerm = findViewById(R.id.btn_grant_perm);
        btnMainStart = findViewById(R.id.btn_main_start);
        inputTitle = findViewById(R.id.input_title);
        inputRouteHint = findViewById(R.id.input_route_hint);
        inputScriptPath = findViewById(R.id.input_script_path);

        boolean openRecovery = getIntent() != null && getIntent().getBooleanExtra("open_recovery", false);
        if (!openRecovery && TermuxBridge.hasRunCommandPermission(this)) {
            ScriptDeployer.dispatchDeploy(this);
        }

        handleDeepLink(getIntent());

        inputTitle.setText(TunnelState.getTitle(this));
        inputRouteHint.setText(TunnelState.getRouteHint(this));
        inputScriptPath.setText(TunnelState.getScriptPath(this));

        btnMainStart.setOnClickListener(v -> {
            if (TunnelState.load(this).status == TunnelState.Status.NO_ADB) {
                startActivity(new Intent(this, RecoveryActivity.class));
            } else {
                TermuxBridge.dispatch(this, "start");
            }
        });
        findViewById(R.id.btn_main_stop).setOnClickListener(v -> TermuxBridge.dispatch(this, "stop"));
        findViewById(R.id.btn_main_check).setOnClickListener(v -> TermuxBridge.dispatch(this, "status"));

        btnGrantPerm.setOnClickListener(v ->
                requestPermissions(new String[]{TermuxBridge.PERMISSION_RUN_COMMAND}, REQ_TERMUX_PERM));

        findViewById(R.id.btn_save_config).setOnClickListener(v -> {
            TunnelState.saveConfig(
                    this,
                    inputTitle.getText().toString(),
                    inputRouteHint.getText().toString(),
                    inputScriptPath.getText().toString()
            );
            WidgetUpdater.refreshAll(this);
            TunnelTileService.requestSync(this);
            Toast.makeText(this, "已保存并刷新小组件", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(TermuxBridge.ACTION_LOCAL_STATE_UPDATED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, filter);
        }
        renderUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(stateReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_TERMUX_PERM) {
            renderUi();
            if (TermuxBridge.hasRunCommandPermission(this)) {
                TermuxBridge.dispatch(this, "status");
            }
        }
    }

    private void renderUi() {
        TunnelState state = TunnelState.load(this);
        statusPill.setBackgroundResource(WidgetUpdater.pillBgFor(state.status));
        statusDot.setImageResource(WidgetUpdater.dotFor(state.status));
        statusText.setTextColor(getColor(WidgetUpdater.pillTextColorFor(state.status)));
        statusText.setText(WidgetUpdater.badgeLabelFor(state.status));

        StringBuilder info = new StringBuilder();
        if (!state.detail.isEmpty()) {
            info.append(state.detail);
        } else {
            info.append(TunnelState.getRouteHint(this));
        }
        if (!state.pid.isEmpty()) {
            info.append("  ·  PID ").append(state.pid);
        }
        if (!state.updatedAt.isEmpty()) {
            info.append("  ·  更新于 ").append(state.updatedAt);
        }
        detailText.setText(info.toString());

        if (state.status == TunnelState.Status.NO_ADB) {
            btnMainStart.setBackgroundResource(R.drawable.bg_btn_restore);
            btnMainStart.setTextColor(getColor(R.color.btn_restore_text));
            btnMainStart.setText("一键恢复");
        } else {
            btnMainStart.setBackgroundResource(R.drawable.bg_btn_start);
            btnMainStart.setTextColor(getColor(R.color.btn_start_text));
            btnMainStart.setText("开启隧道");
        }

        boolean termuxOk = TermuxBridge.isTermuxInstalled(this);
        boolean permOk = TermuxBridge.hasRunCommandPermission(this);

        envTermuxText.setText(termuxOk ? "Termux 状态：已安装 ✓" : "Termux 状态：未检测到 com.termux ✗");
        envPermText.setText(permOk ? "RUN_COMMAND 权限：已授予 ✓" : "RUN_COMMAND 权限：未授予 ✗");
        btnGrantPerm.setVisibility((termuxOk && !permOk) ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleDeepLink(intent);
    }

    private void handleDeepLink(Intent intent) {
        if (intent != null && intent.getBooleanExtra("open_recovery", false)) {
            startActivity(new Intent(this, RecoveryActivity.class));
        }
    }
}
