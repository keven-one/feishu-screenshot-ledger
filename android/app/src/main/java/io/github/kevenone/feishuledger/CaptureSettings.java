package io.github.kevenone.feishuledger;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.view.*;
import android.widget.*;

import java.util.Collections;

/** Preferences here are booleans only, separate from the encrypted ledger connection. */
final class CaptureSettings {
    private static final String DIRECT = "direct_single";

    private CaptureSettings() {}

    static Intent intent(Context c) {
        return new Intent(c, CaptureActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                                | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("capture", Context.MODE_PRIVATE);
    }

    static boolean introduced(Context c) {
        return prefs(c).contains(DIRECT);
    }

    static boolean direct(Context c) {
        return prefs(c).getBoolean(DIRECT, false);
    }

    // A user who adds the tile via System UI may never have opened our settings.
    static void show(MainActivity a, Runnable continueCapture) {
        boolean first = continueCapture != null;
        boolean requestButton = !first && Build.VERSION.SDK_INT >= 33;
        int gap = Math.round(22 * a.getResources().getDisplayMetrics().density);
        ScrollView scroll = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(gap, gap / 2, gap, gap / 2);
        scroll.addView(col);
        String directions =
                first
                        ? ""
                        : (requestButton
                                ? "点「添加按钮」后在系统窗口确认。也可下拉两次，点编辑，把「截图记账」拖到常用区域。\n\n"
                                : "下拉两次，点编辑，把「截图记账」拖到常用区域。\n\n");
        addText(
                a,
                col,
                directions + "在付款页点下拉按钮，按系统提示允许截屏。只截一张，随即停止。整张图会附在所记的每笔账上，账本成员也能看到图里的地址和通知。");
        if (Build.VERSION.SDK_INT < 29) addText(a, col, "旧系统若显示「不再提示」，建议不要勾选。记住授权后，再次触发可能直接截屏记账。");
        CheckBox check = new CheckBox(a);
        check.setText("清晰单笔直接记入飞书");
        check.setTextSize(16);
        check.setChecked(prefs(a).getBoolean(DIRECT, true));
        check.setMinHeight(gap * 2 + gap / 3);
        check.setTextColor(0xff006657);
        col.addView(check);
        addText(
                a,
                col,
                "开启后，已连接账本的清晰单笔会自动上传明细和整张图。多笔或不确定时先核对。分享和选图始终需要点「记入飞书」。"
                        + (!first && Build.VERSION.SDK_INT >= 25
                                ? "\n\n支持手势绑定应用快捷方式的手机可选「截当前屏记账」。请停在付款页触发，直接在桌面点它会截到桌面。"
                                : ""));
        Runnable save =
                () -> {
                    prefs(a).edit().putBoolean(DIRECT, check.isChecked()).apply();
                    if (Build.VERSION.SDK_INT >= 25) addShortcut(a);
                    if (!first) a.refreshCaptureChoice();
                };
        AlertDialog.Builder dlg =
                new AlertDialog.Builder(a)
                        .setTitle(first ? "截取当前屏幕" : "下拉截屏设置")
                        .setView(scroll)
                        .setNegativeButton(
                                "取消",
                                (d, i) -> {
                                    if (first) a.finish();
                                })
                        .setOnCancelListener(
                                d -> {
                                    if (first) a.finish();
                                })
                        .setPositiveButton(
                                first ? "继续" : requestButton ? "添加按钮" : "保存",
                                (d, i) -> {
                                    save.run();
                                    if (first) continueCapture.run();
                                    else if (Build.VERSION.SDK_INT >= 33) requestTile(a);
                                });
        if (requestButton) dlg.setNeutralButton("只保存", (d, i) -> save.run());
        dlg.show();
    }

    private static void addText(Activity a, LinearLayout col, String copy) {
        TextView desc = new TextView(a);
        desc.setTextSize(15);
        desc.setTextColor(0xff334e47);
        desc.setLineSpacing(2, 1.1f);
        desc.setText(copy);
        col.addView(desc);
    }

    @androidx.annotation.RequiresApi(25)
    private static void addShortcut(Activity a) {
        try {
            ShortcutManager mgr = a.getSystemService(ShortcutManager.class);
            if (mgr == null || mgr.isRateLimitingActive()) return;
            ShortcutInfo item =
                    new ShortcutInfo.Builder(a, "capture")
                            .setShortLabel("截当前屏记账")
                            .setActivity(new ComponentName(a, MainActivity.class))
                            .setIcon(Icon.createWithResource(a, R.drawable.ledger_mark))
                            .setIntent(intent(a))
                            .build();
            mgr.addDynamicShortcuts(Collections.singletonList(item));
        } catch (RuntimeException ignored) {
            // Launchers can disable shortcuts. The system tile is independent.
        }
    }

    private static void tell(Activity a, String s) {
        Toast.makeText(a, s, Toast.LENGTH_LONG).show();
    }

    @androidx.annotation.RequiresApi(33)
    private static void requestTile(Activity a) {
        String fallback = "设置已保存。请下拉两次，在编辑面板中添加「截图记账」。";
        try {
            a.getSystemService(StatusBarManager.class)
                    .requestAddTileService(
                            new ComponentName(a, LedgerTileService.class),
                            "截图记账",
                            Icon.createWithResource(a, R.drawable.tile_receipt),
                            a.getMainExecutor(),
                            result -> {
                                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                                        || result
                                                == StatusBarManager
                                                        .TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                                    tell(a, "已添加。请回到付款页，下拉点「截图记账」。");
                                else tell(a, fallback);
                            });
        } catch (RuntimeException e) {
            tell(a, fallback);
        }
    }
}
