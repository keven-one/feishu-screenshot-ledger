package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;

import androidx.exifinterface.media.ExifInterface;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;

@RunWith(AndroidJUnit4.class)
public final class DeviceTest {
    private static final String CODE = "pt-" + "Synthetic" + "Only1234567";
    private static final String URL =
            "https://demo.feishu.cn/base/ExampleOnly2026?table=tblExample&view=vewExample";
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final LedgerStore store = new LedgerStore(app);
    private Uri sample;

    @Before
    public void clean() throws Exception {
        assertTrue(app.getPackageName().endsWith(".dev"));
        store.clear();
    }

    @After
    public void remove() throws Exception {
        if (sample != null) app.getContentResolver().delete(sample, null, null);
        if (app.getPackageName().endsWith(".dev")) {
            store.clear();
            app.getSharedPreferences("capture", Context.MODE_PRIVATE).edit().clear().apply();
        }
    }

    @Test
    public void keyAndAddressEncryptedAtRest() throws Exception {
        assertNull(store.read());
        store.write(LedgerConfig.from(CODE, "小林", URL));
        LedgerConfig data = new LedgerStore(app).read();
        assertEquals("小林", data.member);
        assertEquals(CODE, data.token);
        assertEquals(URL, data.url);
        for (Object v :
                app.getSharedPreferences("ledger", Context.MODE_PRIVATE).getAll().values()) {
            assertFalse(v.toString().contains(CODE));
            assertFalse(v.toString().contains("小林"));
            assertFalse(v.toString().contains(URL));
        }
        store.clear();
        assertNull(store.read());
    }

    private static List<View> children(View v) {
        List<View> all = new ArrayList<>();
        all.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) all.addAll(children(vg.getChildAt(i)));
        }
        return all;
    }

    private static List<View> all(MainActivity a) {
        return children(a.getWindow().getDecorView());
    }

    private static TextView find(MainActivity a, String name) {
        for (View v : all(a))
            if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(name))
                return (TextView) v;
        return null;
    }

    private void waitFor(ActivityScenario<MainActivity> s, String title) {
        long deadline = SystemClock.elapsedRealtime() + 48000;
        AtomicBoolean found = new AtomicBoolean();
        while (SystemClock.elapsedRealtime() < deadline) {
            s.onActivity(a -> found.set(find(a, title) != null));
            if (found.get()) return;
            SystemClock.sleep(200);
        }
        fail("未到达页面 " + title);
    }

    private static void click(MainActivity a, String name) {
        TextView v = find(a, name);
        assertNotNull(name, v);
        assertTrue(name, v.isEnabled());
        if (v instanceof CompoundButton) {
            CompoundButton box = (CompoundButton) v;
            boolean initial = box.isChecked();
            box.performClick();
            assertNotEquals(name, initial, box.isChecked());
        } else assertTrue(name, v.performClick());
    }

    private Intent share(String file) throws Exception {
        if (Build.VERSION.SDK_INT < 29) throw new IllegalStateException();
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, "test-only-" + System.nanoTime() + ".png");
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        ContentResolver r = app.getContentResolver();
        sample = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        assertNotNull(sample);
        try (InputStream in =
                        InstrumentationRegistry.getInstrumentation()
                                .getContext()
                                .getAssets()
                                .open(
                                        file.equals("long") || file.equals("prices")
                                                ? "multi.png"
                                                : file);
                OutputStream out = r.openOutputStream(sample)) {
            if (file.equals("prices")) {
                Bitmap page = Bitmap.createBitmap(1080, 1800, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(page);
                canvas.drawColor(Color.WHITE);
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(Color.BLACK);
                paint.setTextSize(76);
                String[] lines = {"青禾小馆", "午餐 12.50", "晚餐 36.00", "点心 18.00"};
                for (int i = 0; i < lines.length; i++)
                    canvas.drawText(lines[i], 90, 240 + i * 190, paint);
                assertTrue(page.compress(Bitmap.CompressFormat.PNG, 100, out));
                page.recycle();
            } else if (file.equals("long")) {
                Bitmap sampleImage = BitmapFactory.decodeStream(in);
                Bitmap page = Bitmap.createBitmap(1080, 10000, Bitmap.Config.RGB_565);
                Canvas canvas = new Canvas(page);
                canvas.drawColor(Color.WHITE);
                canvas.drawBitmap(sampleImage, 0, 3240, null);
                Paint paint = new Paint();
                paint.setColor(Color.RED);
                canvas.drawRect(0, 0, 1080, 80, paint);
                paint.setColor(Color.BLUE);
                canvas.drawRect(0, 9920, 1080, 10000, paint);
                assertTrue(page.compress(Bitmap.CompressFormat.PNG, 100, out));
                page.recycle();
                sampleImage.recycle();
            } else {
                byte[] part = new byte[8192];
                int n;
                while ((n = in.read(part)) > 0) out.write(part, 0, n);
            }
        }
        return new Intent(app, MainActivity.class)
                .setAction(Intent.ACTION_SEND)
                .setDataAndType(sample, "image/png")
                .putExtra(Intent.EXTRA_STREAM, sample)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    @Test
    public void standaloneOcrAndDiscount() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 29);
        for (String[] row :
                new String[][] {
                    {"pay.png", "青禾咖啡店", "18.80"}, {"single.png", "晴川文具专营店", "26.90"}
                }) {
            try (ActivityScenario<MainActivity> s = ActivityScenario.launch(share(row[0]))) {
                waitFor(s, "核对明细");
                s.onActivity(
                        a -> {
                            assertNotNull(find(a, "已选 1 笔"));
                            assertNotNull(find(a, row[1]));
                            assertNotNull(find(a, "¥" + row[2]));
                            assertNotNull(find(a, "连接飞书"));
                        });
            }
            app.getContentResolver().delete(sample, null, null);
            sample = null;
        }
    }

    @Test
    public void chooseReadPriceWithoutTypingOrSubmitting() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 29);
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(share("prices"))) {
            waitFor(s, "核对明细");
            s.onActivity(
                    a -> {
                        assertNotNull(find(a, "手动输入"));
                        assertNotNull(find(a, "已选 1 笔"));
                        assertNotNull(find(a, "¥12.50"));
                        click(a, "¥36.00");
                        assertTrue(find(a, "已选 1 笔").getText().toString().contains("36.00"));
                        click(a, "¥18.00");
                        assertTrue(find(a, "已选 1 笔").getText().toString().contains("18.00"));
                        assertNotNull(find(a, "连接飞书"));
                    });
        }
    }

    private static final class Local implements LedgerClient.Transport {
        volatile int imageWidth, imageHeight;
        volatile boolean bothEdges;
        final AtomicInteger reads = new AtomicInteger(),
                photos = new AtomicInteger(),
                rows = new AtomicInteger();

        public byte[] send(String method, String path, String type, byte[] body, String key)
                throws IOException {
            assertEquals(CODE, key);
            String reply;
            if (method.equals("GET")) {
                reads.incrementAndGet();
                reply =
                        "{\"code\":0,\"data\":{\"items\":[{\"field_name\":\"商家\",\"type\":1},{\"field_name\":\"金额\",\"type\":2},{\"field_name\":\"分类\",\"type\":3},{\"field_name\":\"收支\",\"type\":3},{\"field_name\":\"成员\",\"type\":1},{\"field_name\":\"付款截图\",\"type\":17}]}}";
            } else if (path.contains("/medias/")) {
                assertTrue(body.length > 1000);
                int start = 0;
                while (start < body.length - 1
                        && !(body[start] == (byte) 255 && body[start + 1] == (byte) 216)) start++;
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(body, start, body.length - start, bounds);
                imageWidth = bounds.outWidth;
                imageHeight = bounds.outHeight;
                bounds.inJustDecodeBounds = false;
                bounds.inSampleSize = 4;
                Bitmap pic =
                        BitmapFactory.decodeByteArray(body, start, body.length - start, bounds);
                bothEdges =
                        Color.red(pic.getPixel(1, 1)) > 230
                                && Color.blue(pic.getPixel(1, pic.getHeight() - 2)) > 230;
                pic.recycle();
                photos.incrementAndGet();
                reply = "{\"code\":0,\"data\":{\"file_token\":\"testPicture\"}}";
            } else {
                int pos = rows.incrementAndGet();
                if (pos == 2) throw new IOException("test timeout");
                reply =
                        "{\"code\":0,\"data\":{\"record\":{\"record_id\":\"recOnlyTest"
                                + pos
                                + "\"}}}";
            }
            return reply.getBytes(StandardCharsets.UTF_8);
        }
    }

    @Test
    public void firstShareSetupPreviewTickPartialSaveRetry() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 29);
        Local local = new Local();
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(share("multi.png"))) {
            waitFor(s, "核对明细");
            s.onActivity(
                    a -> {
                        a.client = new LedgerClient(local);
                        assertNotNull(find(a, "已选 2 笔"));
                        assertNotNull(find(a, "¥68.80"));
                        assertNotNull(find(a, "¥12.50"));
                        assertEquals(0, local.photos.get());
                        click(a, "全选");
                        assertNotNull(find(a, "已选 0 笔"));
                        click(a, "全选");
                        assertNotNull(find(a, "已选 2 笔"));
                        click(a, "连接飞书");
                        List<EditText> inputs = new ArrayList<>();
                        for (View v : all(a)) if (v instanceof EditText) inputs.add((EditText) v);
                        assertEquals(3, inputs.size());
                        assertTrue(inputs.get(0).getHint().toString().contains("pt-"));
                        assertTrue(inputs.get(1).getHint().toString().contains("小林"));
                        inputs.get(0).setText(CODE);
                        inputs.get(1).setText("小林");
                        inputs.get(2).setText(URL);
                        click(a, "检查并保存");
                    });
            waitFor(s, "记入飞书");
            assertEquals(1, local.reads.get());
            assertEquals(0, local.photos.get());
            s.onActivity(a -> click(a, "记入飞书"));
            waitFor(s, "已写入 1 笔");
            s.onActivity(
                    a -> {
                        assertNotNull(find(a, "已选 1 笔"));
                        assertNotNull(find(a, "第 2 笔"));
                        assertNotNull(find(a, "待核实"));
                        click(a, "全选");
                        assertNotNull(find(a, "已选 0 笔"));
                        click(a, "全选");
                        assertNotNull(find(a, "已选 1 笔"));
                        click(a, "记入飞书");
                    });
            waitFor(s, "已记账 2 笔");
            assertEquals(1, local.photos.get());
            assertEquals(3, local.rows.get());
            s.onActivity(
                    a -> {
                        assertNotNull(find(a, "查看账单"));
                        assertNotNull(find(a, "完成"));
                    });
            // Recreating the activity must not replay the SEND intent after opening Feishu.
            s.recreate();
            s.onActivity(
                    a -> {
                        assertNull(find(a, "正在读取截图"));
                        assertNull(find(a, "核对明细"));
                        assertNotNull(find(a, "打开收支明细"));
                        assertNotNull(find(a, "上次已完成记账"));
                    });
            assertEquals(3, local.rows.get());
        }
    }

    @Test
    public void restoredShareNeverDefaultsToReplayingAllRows() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 29);
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(share("multi.png"))) {
            waitFor(s, "核对明细");
            s.onActivity(
                    a -> {
                        click(a, "全选");
                        assertNotNull(find(a, "已选 0 笔"));
                    });
            s.recreate();
            s.onActivity(
                    a -> {
                        assertNull(find(a, "正在读取截图"));
                        assertNull(find(a, "已选 2 笔"));
                        assertNotNull(find(a, "页面已重新打开"));
                        assertNotNull(find(a, "选择一张截图"));
                    });
        }
    }

    @Test
    public void legacyAndModernDecodersHonorJpegOrientation() throws Exception {
        File demo = File.createTempFile("orientation", ".jpg", app.getCacheDir());
        try {
            Bitmap input = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(input);
            c.drawColor(Color.BLUE);
            Paint p = new Paint();
            p.setColor(Color.RED);
            c.drawRect(0, 0, 80, 90, p);
            try (FileOutputStream stream = new FileOutputStream(demo)) {
                assertTrue(input.compress(Bitmap.CompressFormat.JPEG, 95, stream));
            }
            input.recycle();
            ExifInterface exif = new ExifInterface(demo.getPath());
            exif.setAttribute(
                    ExifInterface.TAG_ORIENTATION,
                    Integer.toString(ExifInterface.ORIENTATION_ROTATE_90));
            exif.saveAttributes();
            byte[] data = new byte[(int) demo.length()];
            try (DataInputStream stream = new DataInputStream(new FileInputStream(demo))) {
                stream.readFully(data);
            }
            try (ReceiptImage source = ReceiptImage.decode(data, data.length)) {
                Bitmap preview = source.attachment().preview;
                assertEquals(90, preview.getWidth());
                assertEquals(160, preview.getHeight());
                assertTrue(Color.red(preview.getPixel(20, 30)) > 235);
                assertTrue(Color.blue(preview.getPixel(20, 130)) > 235);
                preview.recycle();
            }
        } finally {
            assertTrue(demo.delete());
        }
    }

    @Test
    public void longScreenshotResolvesTwoOrdersAndKeepsBothEdgesInOneAttachment() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 29);
        store.write(LedgerConfig.from(CODE, "小林", URL));
        Local local = new Local();
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(share("long"))) {
            waitFor(s, "核对明细");
            s.onActivity(
                    a -> {
                        assertNotNull(find(a, "已选 2 笔"));
                        assertNotNull(find(a, "青禾服饰旗舰店"));
                        assertNotNull(find(a, "云朵便利店"));
                        assertNotNull(find(a, "¥68.80"));
                        assertNotNull(find(a, "¥12.50"));
                        a.client = new LedgerClient(local);
                        click(a, "记入飞书");
                    });
            waitFor(s, "已写入 1 笔");
            assertEquals(1, local.photos.get());
            assertTrue(
                    "decoded whole attachment " + local.imageWidth + " x " + local.imageHeight,
                    local.imageWidth >= 540 && local.imageHeight >= 5000);
            assertTrue("both markers must survive", local.bothEdges);
            s.recreate();
            s.onActivity(
                    a -> {
                        assertNotNull(find(a, "上次可能只写入"));
                        assertNull(find(a, "正在读取截图"));
                    });
        }
    }

    private Bitmap fixture(String file) throws Exception {
        try (InputStream in =
                InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(file)) {
            return BitmapFactory.decodeStream(in);
        }
    }

    private void enableDirect(boolean enabled) throws Exception {
        store.write(LedgerConfig.from(CODE, "小林", URL));
        app.getSharedPreferences("capture", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("direct_single", enabled)
                .apply();
    }

    private void focus(ActivityScenario<MainActivity> s) {
        AtomicBoolean ready = new AtomicBoolean();
        for (int i = 0; i < 75; i++) {
            s.onActivity(a -> ready.set(a.foreground()));
            if (ready.get()) return;
            SystemClock.sleep(120);
        }
        fail("测试窗口未取得前台焦点");
    }

    @Test
    public void explicitClearCaptureWritesOnePhotoAndOneRowThenNeverReplays() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 24);
        enableDirect(true);
        for (String file : new String[] {"pay.png", "single.png"}) {
            Local local = new Local();
            Bitmap frame = fixture(file);
            try (ActivityScenario<MainActivity> s = ActivityScenario.launch(MainActivity.class)) {
                focus(s);
                s.onActivity(
                        a -> {
                            a.client = new LedgerClient(local);
                            a.receiveCapture(frame);
                        });
                waitFor(s, "已记账 1 笔");
                assertEquals(1, local.photos.get());
                assertEquals(1, local.rows.get());
                assertEquals(1080, local.imageWidth);
                assertEquals(1740, local.imageHeight);
                s.onActivity(
                        a -> assertNotNull(find(a, file.startsWith("pay") ? "青禾咖啡店" : "晴川文具专营店")));
                s.recreate();
                waitFor(s, "上次已完成");
                assertEquals(1, local.photos.get());
                assertEquals(1, local.rows.get());
            }
        }
    }

    @Test
    public void captureRequiresReviewForMultiDisabledOrInterrupted() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 24);
        for (String mode : new String[] {"multi", "disabled", "interrupted"}) {
            enableDirect(!mode.equals("disabled"));
            Local fake = new Local();
            boolean multiple = mode.equals("multi");
            Bitmap frame = fixture(multiple ? "multi.png" : "single.png");
            try (ActivityScenario<MainActivity> s = ActivityScenario.launch(MainActivity.class)) {
                focus(s);
                s.onActivity(
                        a -> {
                            a.client = new LedgerClient(fake);
                            a.receiveCapture(frame);
                            if (mode.equals("interrupted")) {
                                a.onWindowFocusChanged(false);
                                a.onWindowFocusChanged(true);
                            }
                        });
                waitFor(s, "核对明细");
                assertEquals(0, fake.photos.get());
                assertEquals(0, fake.rows.get());
                s.onActivity(
                        a -> {
                            assertNotNull(find(a, multiple ? "已选 2 笔" : "已选 1 笔"));
                            for (View v : all(a))
                                if (v instanceof CheckBox) assertTrue(((CheckBox) v).isChecked());
                            if (multiple) {
                                click(a, "全选");
                                assertNotNull(find(a, "已选 0 笔"));
                                click(a, "全选");
                                assertNotNull(find(a, "已选 2 笔"));
                            }
                        });
            }
        }
    }

    @Test
    public void publicShareNeverGetsDirectCapturePrivileges() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 29);
        enableDirect(true);
        Local local = new Local();
        Intent i = share("pay.png").putExtra("direct_single", true).putExtra("capture", true);
        try (ActivityScenario<MainActivity> s = ActivityScenario.launch(i)) {
            s.onActivity(a -> a.client = new LedgerClient(local));
            waitFor(s, "核对明细");
            assertEquals(0, local.photos.get());
            assertEquals(0, local.rows.get());
            s.onActivity(a -> click(a, "记入飞书"));
            waitFor(s, "已记账 1 笔");
            assertEquals(1, local.rows.get());
        }
    }

    @Test
    public void screenshotEntryPointsArePrivateAndBlankFramesRejected() throws Exception {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 24);
        android.content.pm.PackageManager pm = app.getPackageManager();
        assertFalse(pm.getActivityInfo(new ComponentName(app, CaptureActivity.class), 0).exported);
        assertFalse(pm.getServiceInfo(new ComponentName(app, ProjectionService.class), 0).exported);
        assertEquals(
                "android.permission.BIND_QUICK_SETTINGS_TILE",
                pm.getServiceInfo(new ComponentName(app, LedgerTileService.class), 0).permission);
        Bitmap raw = Bitmap.createBitmap(512, 768, Bitmap.Config.ARGB_8888);
        raw.eraseColor(Color.BLACK);
        assertTrue(ProjectionService.blank(raw));
        raw.eraseColor(Color.WHITE);
        assertTrue(ProjectionService.blank(raw));
        raw.recycle();
        Bitmap real = fixture("pay.png");
        assertFalse(ProjectionService.blank(real));
        real.recycle();
    }
}
