package io.github.kevenone.feishuledger;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.Display;

import java.nio.ByteBuffer;

/** One visible, user-authorized capture. Release every projection resource before OCR or upload. */
@androidx.annotation.RequiresApi(24)
public final class ProjectionService extends Service {
    private static final String CHANNEL = "one-frame";
    private static final String FAILED = "没有取得画面，请回到付款页重试或分享截图。";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MediaProjection.Callback callback =
            new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    done(null, "系统已停止截屏，未记账。");
                }
            };
    private String id;
    private MediaProjection projection;
    private ImageReader reader;
    private VirtualDisplay mirror;
    private Display display;
    private int rotation;
    private boolean closing, waitingForDisplay;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public int onStartCommand(Intent request, int flags, int startId) {
        if (id != null) return START_NOT_STICKY;
        id = request == null ? null : request.getAction();
        try {
            // Even a cancelled startForegroundService request must fulfill its startup contract.
            foregroundNotification();
            Intent grant = CaptureActivity.consume(id);
            if (grant == null) {
                done(null, FAILED);
                return START_NOT_STICKY;
            }
            projection =
                    getSystemService(MediaProjectionManager.class)
                            .getMediaProjection(Activity.RESULT_OK, grant);
            projection.registerCallback(callback, main);
            display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            rotation = display.getRotation();
            DisplayMetrics dm = new DisplayMetrics();
            display.getRealMetrics(dm);
            double factor =
                    Math.min(
                            1d,
                            Math.min(
                                    3000d / Math.max(dm.widthPixels, dm.heightPixels),
                                    Math.sqrt(
                                            Math.min(
                                                            5_000_000L,
                                                            Runtime.getRuntime().maxMemory() / 24L)
                                                    / ((double) dm.widthPixels
                                                            * dm.heightPixels))));
            int width = Math.max(1, (int) (dm.widthPixels * factor));
            int height = Math.max(1, (int) (dm.heightPixels * factor));
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(this::frame, main);
            mirror =
                    projection.createVirtualDisplay(
                            "ScreenshotLedger",
                            width,
                            height,
                            dm.densityDpi,
                            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                            reader.getSurface(),
                            null,
                            main);
            if (mirror == null) done(null, FAILED);
            else main.postDelayed(() -> done(null, FAILED), 6500);
        } catch (RuntimeException | OutOfMemoryError failure) {
            done(null, FAILED);
        }
        return START_NOT_STICKY;
    }

    private void foregroundNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class)
                    .createNotificationChannel(
                            new NotificationChannel(
                                    CHANNEL, "单次截屏", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else b = new Notification.Builder(this);
        Notification n =
                b.setSmallIcon(R.drawable.tile_receipt)
                        .setContentTitle("截图记账")
                        .setContentText("正在截取一张图，完成后立即停止")
                        .setOngoing(true)
                        .setCategory(Notification.CATEGORY_SERVICE)
                        .build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(17, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(17, n);
    }

    // On some systems ImageReader signals a zero-filled buffer before the first
    // composition. Do not materialize it. An opaque black or white frame already
    // counts as a real screen and will immediately end this session.
    static boolean uninitialized(ByteBuffer pixels, int width, int height, int rowStride) {
        int start = pixels.position();
        for (int y = 0; y < height; y++) {
            int row = start + rowStride * y;
            int end = row + width * 4;
            int i = row;
            for (; i + 8 <= end; i += 8) if (pixels.getLong(i) != 0L) return false;
            if (i < end && pixels.getInt(i) != 0) return false;
        }
        return true;
    }

    private void frame(ImageReader src) {
        if (closing || src != reader) return;
        Bitmap picture;
        try (Image image = src.acquireLatestImage()) {
            if (image == null) return;
            if (display.getRotation() != rotation) throw new IllegalStateException();
            Image.Plane plane = image.getPlanes()[0];
            if (plane.getPixelStride() == 4
                    && uninitialized(
                            plane.getBuffer(),
                            image.getWidth(),
                            image.getHeight(),
                            plane.getRowStride())) {
                if (!waitingForDisplay) {
                    waitingForDisplay = true;
                    main.postDelayed(() -> setOutput(false), 100);
                    main.postDelayed(() -> done(null, "没有可用画面，未上传。请在允许截屏的页面重试。"), 1200);
                }
                return;
            }
            picture = copy(image);
        } catch (RuntimeException | OutOfMemoryError e) {
            done(null, FAILED);
            return;
        }
        if (blank(picture)) {
            picture.recycle();
            done(null, "页面为空或不允许截屏，未上传。请换到可截图的订单页。");
        } else done(picture, null);
    }

    // A stationary page may never produce another frame after an empty startup buffer.
    // Reattach the same reader once, leaving the compositor time to process the detach.
    // No new projection or display. close() cancels both callbacks on success or revocation.
    private void setOutput(boolean attach) {
        if (closing) return;
        try {
            mirror.setSurface(attach ? reader.getSurface() : null);
            if (!attach) main.postDelayed(() -> setOutput(true), 80);
        } catch (RuntimeException failure) {
            done(null, FAILED);
        }
    }

    // Some devices omit padding after the last row. Copy just the visible pixels.
    private static Bitmap copy(Image image) {
        int w = image.getWidth(), h = image.getHeight(), bytes = w * 4;
        Image.Plane p = image.getPlanes()[0];
        if (p.getPixelStride() != 4 || p.getRowStride() < bytes) throw new IllegalStateException();
        ByteBuffer src = p.getBuffer();
        ByteBuffer pixels = src;
        if (p.getRowStride() != bytes) {
            pixels = ByteBuffer.allocateDirect(bytes * h);
            int base = src.position(), limit = src.limit();
            for (int y = 0; y < h; y++) {
                int pos = base + y * p.getRowStride();
                src.limit(limit);
                src.position(pos);
                src.limit(pos + bytes);
                pixels.put(src);
            }
            pixels.flip();
        }
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.copyPixelsFromBuffer(pixels);
        return bitmap;
    }

    static boolean blank(Bitmap b) {
        int hi = 0, lo = 255;
        for (int y = 5; y < 45; y++)
            for (int x = 1; x < 29; x++) {
                int c = b.getPixel(b.getWidth() * x / 30, b.getHeight() * y / 50);
                int v = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3;
                hi = Math.max(hi, v);
                lo = Math.min(lo, v);
                if (hi - lo > 15) return false;
            }
        return true;
    }

    private void done(Bitmap picture, String issue) {
        if (closing) {
            if (picture != null) picture.recycle();
            return;
        }
        close();
        stopSelf();
        CaptureActivity.deliver(id, picture, issue);
    }

    private void close() {
        closing = true;
        main.removeCallbacksAndMessages(null);
        if (reader != null) safely(() -> reader.setOnImageAvailableListener(null, null));
        if (mirror != null) safely(mirror::release);
        if (reader != null) safely(reader::close);
        if (projection != null) {
            safely(() -> projection.unregisterCallback(callback));
            safely(projection::stop);
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private static void safely(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ignored) {
            // A revoked or already torn down surface must not prevent the other releases.
        }
    }

    @Override
    public void onDestroy() {
        if (!closing) {
            close();
            CaptureActivity.deliver(id, null, FAILED);
        }
        super.onDestroy();
    }
}
