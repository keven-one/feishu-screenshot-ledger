package io.github.kevenone.feishuledger;

import android.app.PendingIntent;
import android.content.*;
import android.os.Build;
import android.service.quicksettings.*;

/** Only System UI can bind this service. No recording or network I/O happens in the tile. */
@androidx.annotation.RequiresApi(24)
public final class LedgerTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= 29) tile.setSubtitle("截取当前屏幕");
            tile.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        if (isLocked()) unlockAndRun(this::launch);
        else launch();
    }

    // The PendingIntent overload is only present on API 34+. API 24–33 require the Intent overload.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @SuppressWarnings("deprecation")
    private void launch() {
        Intent intent = CaptureSettings.intent(this);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pending =
                        PendingIntent.getActivity(
                                this,
                                0,
                                intent,
                                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                startActivityAndCollapse(pending);
            } else startActivityAndCollapse(intent);
        } catch (RuntimeException e) {
            android.widget.Toast.makeText(
                            this, "系统未打开截屏，请从截图缩略图分享。", android.widget.Toast.LENGTH_LONG)
                    .show();
        }
    }
}
