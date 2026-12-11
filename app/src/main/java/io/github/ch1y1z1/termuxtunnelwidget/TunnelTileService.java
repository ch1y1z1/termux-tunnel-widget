package io.github.ch1y1z1.termuxtunnelwidget;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.Context;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class TunnelTileService extends TileService {

    private static final long LISTEN_REFRESH_COOLDOWN_MS = 5_000L;

    @Override
    public void onStartListening() {
        super.onStartListening();
        renderTile();
        TunnelState state = TunnelState.load(this);
        if (System.currentTimeMillis() - state.lastCheckMs > LISTEN_REFRESH_COOLDOWN_MS
                && TermuxBridge.hasRunCommandPermission(this)) {
            TermuxBridge.dispatch(this, "status");
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        TunnelState state = TunnelState.load(this);
        if (state.status == TunnelState.Status.NO_ADB) {
            try {
                Intent intent = new Intent(this, RecoveryActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                if (Build.VERSION.SDK_INT >= 34) {
                    PendingIntent pi = PendingIntent.getActivity(
                            this,
                            311,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    );
                    startActivityAndCollapse(pi);
                } else {
                    startActivityAndCollapse(intent);
                }
            } catch (Exception ignored) {
            }
            return;
        }
        TermuxBridge.dispatch(this, "toggle");
        renderTile();
    }

    private void renderTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        TunnelState state = TunnelState.load(this);
        tile.setLabel(TunnelState.getTitle(this));

        String subtitle;
        switch (state.status) {
            case ON:
                tile.setState(Tile.STATE_ACTIVE);
                subtitle = state.detail.isEmpty() ? "运行中" : state.detail;
                break;
            case NO_ADB:
                tile.setState(Tile.STATE_ACTIVE);
                subtitle = "点按恢复 ADB";
                break;
            case BUSY:
                tile.setState(Tile.STATE_INACTIVE);
                subtitle = state.detail.isEmpty() ? "检测中..." : state.detail;
                break;
            case ERROR:
                tile.setState(Tile.STATE_INACTIVE);
                subtitle = "需检查权限";
                break;
            default:
                tile.setState(Tile.STATE_INACTIVE);
                subtitle = "已停止";
                break;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            tile.setSubtitle(subtitle);
        }
        tile.updateTile();
    }

    public static void requestSync(Context ctx) {
        try {
            TileService.requestListeningState(
                    ctx.getApplicationContext(),
                    new ComponentName(ctx.getApplicationContext(), TunnelTileService.class)
            );
        } catch (Exception ignored) {
            // Safe no-op if tile has not been added to Quick Settings yet
        }
    }
}
