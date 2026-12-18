package io.github.kevenone.feishuledger;

import android.content.ContentResolver;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;

import androidx.exifinterface.media.ExifInterface;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** A single input snapshot. OCR never has to read a downscaled long attachment. */
final class ReceiptImage implements AutoCloseable {
    private static final int BAND = 2000, MARGIN = 160;
    private static final long HEAP = Runtime.getRuntime().maxMemory();
    private static final long PIXELS = Math.min(12_000_000L, HEAP / 16);
    private static final long MAX_SOURCE = Math.min(32L * 1024 * 1024, HEAP / 4);
    private Bitmap image;
    private final BitmapRegionDecoder regions;
    private final int width, height;

    static final class Attachment {
        final byte[] jpeg;
        final Bitmap preview;

        Attachment(byte[] jpeg, Bitmap preview) {
            this.jpeg = jpeg;
            this.preview = preview;
        }
    }

    // The capture service transfers sole ownership, without a file or a Binder-sized payload.
    static ReceiptImage fromCapture(Bitmap bitmap) {
        return new ReceiptImage(bitmap, null);
    }

    private ReceiptImage(Bitmap b, BitmapRegionDecoder r) {
        image = b;
        regions = r;
        width = r == null ? b.getWidth() : r.getWidth();
        height = r == null ? b.getHeight() : r.getHeight();
    }

    // Decode bounds, bands and JPEG from the same bytes even for a nonseekable content URI.
    private static final class Bytes extends ByteArrayOutputStream {
        byte[] data() {
            return buf;
        }
    }

    static ReceiptImage open(ContentResolver resolver, Uri src) throws IOException {
        Bytes data = new Bytes();
        try (InputStream in = resolver.openInputStream(src)) {
            if (in == null) throw new IOException();
            byte[] part = new byte[16384];
            int n;
            while ((n = in.read(part)) != -1) {
                if (n == 0 || Thread.currentThread().isInterrupted()) throw new IOException();
                if (data.size() + n > MAX_SOURCE) throw new TooLarge();
                data.write(part, 0, n);
            }
        }
        return decode(data.data(), data.size());
    }

    static final class TooLarge extends IOException {}

    static ReceiptImage decode(byte[] bytes, int length) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, length, o);
        int w = o.outWidth, h = o.outHeight;
        if (w < 20 || h < 20) throw new IOException();
        if (w > 35000 || h > 35000) throw new TooLarge();
        boolean tall = h > 3000 && h > 2 * w;
        boolean legacy = Build.VERSION.SDK_INT < 28;
        int angle = 0;
        boolean flip = false;
        if (legacy || tall) {
            try {
                ExifInterface exif = new ExifInterface(new ByteArrayInputStream(bytes, 0, length));
                angle = exif.getRotationDegrees();
                flip = exif.isFlipped();
            } catch (IOException ignored) {
                /* Images without orientation metadata are upright. */
            }
        }
        if (tall && angle == 0 && !flip) {
            try {
                BitmapRegionDecoder decoder =
                        BitmapRegionDecoder.newInstance(bytes, 0, length, false);
                if (decoder != null) return new ReceiptImage(null, decoder);
            } catch (IOException ignored) {
                /* Some codecs only support decoding the whole image. */
            }
        }
        Bitmap result;
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.Source source =
                    ImageDecoder.createSource(ByteBuffer.wrap(bytes, 0, length));
            result =
                    ImageDecoder.decodeBitmap(
                            source,
                            (decoder, info, unused) -> {
                                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                                int x = info.getSize().getWidth(), y = info.getSize().getHeight();
                                double f =
                                        Math.min(
                                                Math.min(1d, 3000d / Math.max(x, y)),
                                                Math.sqrt((double) PIXELS / ((long) x * y)));
                                decoder.setTargetSize(
                                        Math.max(1, (int) (x * f)), Math.max(1, (int) (y * f)));
                            });
        } else {
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample(w, h, 3000);
            result = BitmapFactory.decodeByteArray(bytes, 0, length, o);
            if (result == null) throw new IOException();
            if (flip || angle != 0) {
                Matrix m = new Matrix();
                if (flip) m.setScale(-1, 1);
                m.postRotate(angle);
                Bitmap upright =
                        Bitmap.createBitmap(
                                result, 0, 0, result.getWidth(), result.getHeight(), m, true);
                if (result != upright) result.recycle();
                result = upright;
            }
        }
        return new ReceiptImage(result, null);
    }

    private static int sample(int w, int h, int edge) {
        int s = 1;
        while (Math.max(w, h) > edge * s || (long) w * h > PIXELS * s * s) s *= 2;
        return s;
    }

    private Bitmap region(int top, int bottom, int step) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = step;
        Bitmap b = regions.decodeRegion(new Rect(0, top, width, bottom), o);
        if (b == null) throw new IOException();
        return b;
    }

    float captureScale() {
        long scaledPixels = (long) (width * 1.18f) * (long) (height * 1.18f);
        return scaledPixels <= Math.min(PIXELS, 5_600_000L) ? 1.18f : .80f;
    }

    float secondScale() {
        if (regions != null) return width <= 1200 ? 1.25f : .78f;
        return Math.max(width, height) > 2350 ? .78f : 1.18f;
    }

    String recognize(TextRecognizer ocr, float scale) throws Exception {
        int step = 1;
        if (regions != null)
            while (width > 1700 * step || (long) width * (BAND + 2 * MARGIN) > PIXELS * step)
                step *= 2;
        int count = regions == null ? 1 : (height + BAND * step - 1) / (BAND * step);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            int start = i * height / count, end = (i + 1) * height / count;
            int top = Math.max(0, start - MARGIN * step),
                    bottom = Math.min(height, end + MARGIN * step);
            Bitmap base = regions == null ? image : region(top, bottom, step);
            Bitmap tile =
                    scale == 1f
                            ? base
                            : Bitmap.createScaledBitmap(
                                    base,
                                    Math.max(1, Math.round(base.getWidth() * scale)),
                                    Math.max(1, Math.round(base.getHeight() * scale)),
                                    true);
            Text recognized =
                    Tasks.await(ocr.process(InputImage.fromBitmap(tile, 0)), 35, TimeUnit.SECONDS);
            // Every line has one owner. The margin provides context on both sides of a seam.
            float pixels = (float) tile.getHeight() / (bottom - top);
            String page = order(recognized, (start - top) * pixels, (end - top) * pixels);
            out.append(count == 1 ? rereadBranch(ocr, tile, recognized, page) : page);
            if (tile != base) tile.recycle();
            if (base != image) base.recycle();
        }
        return out.toString();
    }

    // The whole-page pass can confuse similar characters in small Chinese branch names.
    // Limit the extra work to one short line on a single screen; never mix two orders.
    private static String rereadBranch(
            TextRecognizer ocr, Bitmap tile, Text recognized, String page)
            throws InterruptedException {
        if (!BranchName.eligible(page)) return page;
        Text.Line target = null;
        for (Text.TextBlock block : recognized.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                if (!BranchName.candidate(line.getText())) continue;
                if (target != null) return page;
                target = line;
            }
        }
        if (target == null || target.getBoundingBox() == null) return page;
        String original = target.getText();
        String wholeLine = "\n" + original + "\n";
        if (!("\n" + page).contains(wholeLine)) return page;
        Rect box = new Rect(target.getBoundingBox());
        int height = box.height();
        if (height < 10 || height > 256 || box.width() > height * 36 || box.width() < height)
            return page;
        int pad = Math.round(height * .30f);
        box.inset(-pad, -pad);
        if (!box.intersect(0, 0, tile.getWidth(), tile.getHeight())) return page;
        Bitmap region = Bitmap.createBitmap(tile, box.left, box.top, box.width(), box.height());
        try {
            String a = readLine(ocr, region, 40f / height);
            String b = readLine(ocr, region, 56f / height);
            String c = a != null && a.equals(b) ? null : readLine(ocr, region, 100f / height);
            String best = BranchName.resolve(original, a, b, c);
            return ("\n" + page).replace(wholeLine, "\n" + best + "\n").substring(1);
        } catch (InterruptedException interrupted) {
            throw interrupted;
        } catch (Exception unavailable) {
            return page;
        } finally {
            if (region != tile) region.recycle();
        }
    }

    private static String readLine(TextRecognizer ocr, Bitmap region, float scale)
            throws Exception {
        Bitmap resized =
                Bitmap.createScaledBitmap(
                        region,
                        Math.max(1, Math.round(region.getWidth() * scale)),
                        Math.max(1, Math.round(region.getHeight() * scale)),
                        true);
        Text text =
                Tasks.await(ocr.process(InputImage.fromBitmap(resized, 0)), 3, TimeUnit.SECONDS);
        if (resized != region) resized.recycle();
        String result = null;
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                if (!BranchName.candidate(line.getText())) continue;
                if (result != null) return null;
                result = line.getText();
            }
        }
        return result;
    }

    Attachment attachment() throws IOException {
        if (image == null) image = region(0, height, sample(width, height, 15000));
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        if (!image.compress(Bitmap.CompressFormat.JPEG, 80, encoded)) throw new IOException();
        float f = Math.min(1f, 3000f / Math.max(image.getWidth(), image.getHeight()));
        Bitmap preview =
                f == 1f
                        ? image
                        : Bitmap.createScaledBitmap(
                                image,
                                Math.max(1, Math.round(image.getWidth() * f)),
                                Math.max(1, Math.round(image.getHeight() * f)),
                                true);
        if (preview == image) image = null;
        return new Attachment(encoded.toByteArray(), preview);
    }

    @Override
    public void close() {
        if (regions != null) regions.recycle();
        if (image != null) image.recycle();
    }

    private static String order(Text text, float startY, float endY) {
        ArrayList<Text.Line> lines = new ArrayList<>();
        boolean hasBounds = false;
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line l : block.getLines()) {
                Rect rect = l.getBoundingBox();
                if (rect == null) continue;
                hasBounds = true;
                if (rect.centerY() >= startY && rect.centerY() < endY) lines.add(l);
            }
        }
        Collections.sort(
                lines,
                (a, b) ->
                        Integer.compare(
                                a.getBoundingBox().centerY(), b.getBoundingBox().centerY()));
        if (!hasBounds) return text.getText() + "\n";
        StringBuilder out = new StringBuilder();
        int start = 0;
        while (start < lines.size()) {
            Rect base = lines.get(start).getBoundingBox();
            int j = start + 1;
            while (j < lines.size()) {
                Rect next = lines.get(j).getBoundingBox();
                if (next.centerY() - base.centerY() > Math.min(base.height(), next.height()) * .55)
                    break;
                j++;
            }
            List<Text.Line> cohort = lines.subList(start, j);
            Collections.sort(
                    cohort,
                    (a, b) -> Integer.compare(a.getBoundingBox().left, b.getBoundingBox().left));
            for (Text.Line l : cohort) out.append(l.getText()).append('\n');
            start = j;
        }
        return out.toString();
    }
}
