package io.github.kevenone.feishuledger;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.media.projection.*;
import android.os.*;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.UUID;

/**
 * Transparent only while the user is authorizing and waiting for a single frame. This activity is
 * private. Its launch intent never supplies a permission, image or ledger.
 */
@androidx.annotation.RequiresApi(24)
public final class CaptureActivity extends MainActivity {
    private static final int REQUEST = 71;
    private static final int SETTLE_MS = 500;
    // Service and activity run on the same main looper. The random session id is not a permission.
    private static WeakReference<CaptureActivity> owner = new WeakReference<>(null);
    // A fresh task is needed to capture the *current* app. Keep only the latest receipt task.
    // Canceling the next consent dialog must not dispose of a pending review.
    private static WeakReference<CaptureActivity> previous = new WeakReference<>(null);
    private final String session = UUID.randomUUID().toString();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Intent grant;
    private boolean waiting, starting;
    private final Runnable launch = this::launchService;

    @Override
    boolean startFrame() {
        CaptureActivity prior = previous.get();
        if (prior != null && prior.working()) {
            error("上一笔还在处理，请等飞书回复后再截屏。");
            return true;
        }
        KeyguardManager lock = getSystemService(KeyguardManager.class);
        if (lock == null || lock.isKeyguardLocked() || isInMultiWindowMode()) {
            error("请先解锁，在全屏付款页再点一次「截图记账」。");
            return true;
        }
        CaptureActivity pending = owner.get();
        if (pending != null && pending != this) {
            if (pending.starting || pending.foreground()) {
                error("正在截屏，请稍候。");
                return true;
            }
            // Home can leave the disclosure or OS prompt in an excluded task.
            // Only a fresh tap can replace it. Its old result can no longer be consumed.
            pending.release();
            pending.finishAndRemoveTask();
        }
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        owner = new WeakReference<>(this);
        if (CaptureSettings.introduced(this)) ask();
        else CaptureSettings.show(this, this::ask);
        return true;
    }

    private void ask() {
        if (owner.get() != this || isFinishing() || isDestroyed()) return;
        try {
            MediaProjectionManager mgr = getSystemService(MediaProjectionManager.class);
            Intent request =
                    Build.VERSION.SDK_INT >= 34
                            ? mgr.createScreenCaptureIntent(
                                    MediaProjectionConfig.createConfigForDefaultDisplay())
                            : mgr.createScreenCaptureIntent();
            waiting = true;
            startActivityForResult(request, REQUEST);
        } catch (RuntimeException e) {
            error("系统不支持此次截屏，可从截图缩略图分享。");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQUEST || !waiting || owner.get() != this) return;
        waiting = false;
        if (result != RESULT_OK || data == null) {
            release();
            finish();
            return;
        }
        grant = data;
        main.postDelayed(() -> error("本次截屏超时，未记账。请在订单页重新尝试。"), 12000);
        settle();
    }

    @Override
    protected void onResume() {
        super.onResume();
        settle();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused && starting && owner.get() == this) error("已离开当前页面，本次未记账。");
        else settle();
    }

    private void settle() {
        main.removeCallbacks(launch);
        if (owner.get() == this && grant != null && foreground() && !starting)
            main.postDelayed(launch, SETTLE_MS);
    }

    private void launchService() {
        if (owner.get() != this || grant == null || starting) return;
        if (!foreground() || isInMultiWindowMode()) {
            error("请回到全屏付款页后重试。");
            return;
        }
        starting = true;
        Intent job = new Intent(this, ProjectionService.class).setAction(session);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(job);
            else startService(job);
        } catch (RuntimeException e) {
            error("无法启动系统截屏，请从截图缩略图分享。");
        }
    }

    // Hand off the system result exactly once. Never accept permission data in a launch intent.
    static Intent consume(String id) {
        CaptureActivity a = owner.get();
        if (a == null || !a.session.equals(id) || !a.starting || !a.foreground()) return null;
        Intent once = a.grant;
        a.grant = null;
        return once;
    }

    static void deliver(String id, Bitmap frame, String problem) {
        CaptureActivity a = owner.get();
        if (a == null || !a.session.equals(id)) {
            if (frame != null) frame.recycle();
            return;
        }
        a.starting = false;
        a.release();
        if (frame == null || !a.foreground() || a.isInMultiWindowMode()) {
            if (frame != null) frame.recycle();
            a.error(problem == null ? "页面已切换，本次未记账。" : problem);
            return;
        }
        CaptureActivity prior = previous.get();
        if (prior != null && prior != a && !prior.isFinishing() && !prior.isDestroyed()) {
            if (prior.working()) {
                frame.recycle();
                a.error("上一笔还在处理，请稍后重试。");
                return;
            }
            prior.finishAndRemoveTask();
        }
        previous = new WeakReference<>(a);
        a.receiveCapture(frame);
        a.makeReviewReachable();
    }

    // Expose the protected review task, never the transparent permission window.
    // When the OS recreates it MainActivity restores a status message only.
    @SuppressWarnings("deprecation")
    private void makeReviewReachable() {
        try {
            for (ActivityManager.AppTask task :
                    getSystemService(ActivityManager.class).getAppTasks()) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                if (info != null
                        && (Build.VERSION.SDK_INT >= 29 ? info.taskId : info.id) == getTaskId()) {
                    task.setExcludeFromRecents(false);
                    break;
                }
            }
        } catch (RuntimeException ignored) {
            // Some manufacturer launchers restrict changes to recent tasks.
        }
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        // Service consumes the grant only *after* entering foreground. If delivery is
        // pending, revoke ownership and let that service start and stop itself safely.
        boolean promoted = starting && grant == null;
        grant = null;
        waiting = false;
        if (owner.get() == this) {
            owner.clear();
            if (promoted) stopService(new Intent(this, ProjectionService.class));
        }
        starting = false;
    }

    private void error(String msg) {
        release();
        if (!isFinishing() && !isDestroyed()) {
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onPause() {
        if (owner.get() == this && (starting || grant != null)) error("已离开当前页面，本次未记账。");
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (owner.get() == this && !waiting && !starting && grant == null) {
            release();
            finish();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        release();
        if (previous.get() == this) previous.clear();
        super.onDestroy();
    }
}
