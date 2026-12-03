package com.smartlibrary.app.utils;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.smartlibrary.app.demo.LibraryRules;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Chuẩn bị ảnh thẻ: cắt giữa theo tỉ lệ 3×4, thu nhỏ, nén JPEG lặp và kiểm tra kích thước
 * byte THỰC TẾ sau nén (≤ {@link LibraryRules#MAX_CARD_PHOTO_BYTES}). Không suy ra kích thước từ độ phân giải.
 * Chạy trên luồng nền.
 */
public final class PhotoCompressor {
    /** Kích thước thử lần lượt: 120×160, tối thiểu 96×128. */
    public static final int[][] SIZES = {{120, 160}, {96, 128}};
    /** Chất lượng JPEG giảm dần, thấp nhất 35. */
    public static final int[] QUALITIES = {95, 85, 75, 65, 55, 45, 35};
    /** Cạnh dài tối đa khi giải mã ảnh gốc (đủ cho cắt 3×4, tránh tốn bộ nhớ). */
    private static final int DECODE_MAX = 1600;

    public enum Stage { TYPE_ERROR, SIZE_ERROR, OK, TOO_BIG }

    /** Một lần nén thử. */
    public static final class Attempt {
        public final int w, h, quality, bytes;

        Attempt(int w, int h, int quality, int bytes) { this.w = w; this.h = h; this.quality = quality; this.bytes = bytes; }

        public boolean fits() { return bytes <= LibraryRules.MAX_CARD_PHOTO_BYTES; }
    }

    public static final class Outcome {
        public Stage stage;
        public String name;
        public long sourceBytes;
        public int srcW, srcH, cropW, cropH;
        public Bitmap source;
        public final List<Attempt> attempts = new ArrayList<>();
        /** Ảnh JPEG cuối cùng (chỉ khi OK). */
        public byte[] jpeg;
        public Attempt fin;
        /** Ảnh giải mã lại từ chính byte JPEG đã nén, để xem trước đúng chất lượng. */
        public Bitmap preview;

        public Attempt smallest() { return attempts.isEmpty() ? null : attempts.get(attempts.size() - 1); }
    }

    private PhotoCompressor() {}

    /** Đọc ảnh người dùng chọn: chỉ JPG/PNG, tối đa 2 MB (giới hạn giao diện demo). */
    public static Outcome fromUri(ContentResolver cr, Uri uri) {
        Outcome o = new Outcome();
        o.name = displayName(cr, uri);
        String type = cr.getType(uri);
        if (type == null || !(type.equals("image/jpeg") || type.equals("image/png"))) { o.stage = Stage.TYPE_ERROR; return o; }
        o.sourceBytes = byteSize(cr, uri);
        if (o.sourceBytes > LibraryRules.MAX_SOURCE_PHOTO_BYTES) { o.stage = Stage.SIZE_ERROR; return o; }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = cr.openInputStream(uri)) { BitmapFactory.decodeStream(in, null, bounds); }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) { o.stage = Stage.TYPE_ERROR; return o; }
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (opt.inSampleSize * 2) >= DECODE_MAX) opt.inSampleSize *= 2;
            Bitmap bmp;
            try (InputStream in = cr.openInputStream(uri)) { bmp = BitmapFactory.decodeStream(in, null, opt); }
            if (bmp == null) { o.stage = Stage.TYPE_ERROR; return o; }
            return compress(bmp, o.name, o.sourceBytes, bounds.outWidth, bounds.outHeight);
        } catch (IOException | SecurityException e) {
            o.stage = Stage.TYPE_ERROR;
            return o;
        }
    }

    /** Ảnh mẫu dựng sẵn: chân dung nền trơn (dễ nén) hoặc nhiễu màu (không thể nén đủ nhỏ). */
    public static Outcome sample(boolean noisy) {
        Bitmap bmp = noisy ? noise() : portrait();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out);
        return compress(bmp, noisy ? "anh-mau-kho-nen.jpg" : "anh-mau-chan-dung.jpg", out.size(), bmp.getWidth(), bmp.getHeight());
    }

    static Outcome compress(Bitmap src, String name, long sourceBytes, int origW, int origH) {
        Outcome o = new Outcome();
        o.name = name; o.sourceBytes = sourceBytes; o.srcW = origW; o.srcH = origH; o.source = src;
        int W = src.getWidth(), H = src.getHeight();
        float cw = W, ch = W * 4f / 3f;
        if (ch > H) { ch = H; cw = H * 3f / 4f; }
        float scale = (float) origW / W;
        o.cropW = Math.round(cw * scale); o.cropH = Math.round(ch * scale);
        int sx = Math.round((W - cw) / 2f), sy = Math.round((H - ch) / 2f);
        Rect crop = new Rect(sx, sy, sx + Math.round(cw), sy + Math.round(ch));
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        for (int[] size : SIZES) {
            Bitmap scaled = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(scaled);
            c.drawColor(Color.WHITE);
            c.drawBitmap(src, crop, new Rect(0, 0, size[0], size[1]), paint);
            for (int q : QUALITIES) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, q, out);
                Attempt a = new Attempt(size[0], size[1], q, out.size());
                o.attempts.add(a);
                if (a.fits()) {
                    o.jpeg = out.toByteArray();
                    o.fin = a;
                    o.preview = BitmapFactory.decodeByteArray(o.jpeg, 0, o.jpeg.length);
                    o.stage = Stage.OK;
                    return o;
                }
            }
        }
        o.stage = Stage.TOO_BIG;
        return o;
    }

    private static String displayName(ContentResolver cr, Uri uri) {
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (RuntimeException ignored) { }
        String last = uri.getLastPathSegment();
        return last == null ? "anh.jpg" : last;
    }

    /** Kích thước tệp gốc; nếu nhà cung cấp không báo thì đếm byte (dừng khi vượt giới hạn). */
    private static long byteSize(ContentResolver cr, Uri uri) {
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } catch (RuntimeException ignored) { }
        long n = 0;
        try (InputStream in = cr.openInputStream(uri)) {
            if (in == null) return 0;
            byte[] buf = new byte[16 * 1024];
            int r;
            while ((r = in.read(buf)) > 0) {
                n += r;
                if (n > LibraryRules.MAX_SOURCE_PHOTO_BYTES) break;
            }
        } catch (IOException ignored) { }
        return n;
    }

    private static Bitmap portrait() {
        Bitmap b = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, 1200, Color.parseColor("#DCEFE4"), Color.parseColor("#8ED3AE"), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 900, 1200, p);
        p.setShader(null);
        p.setColor(Color.parseColor("#1A4D40"));
        c.drawOval(new RectF(70, 830, 830, 1670), p);
        p.setColor(Color.parseColor("#E8C9A8"));
        c.drawOval(new RectF(260, 280, 640, 760), p);
        p.setColor(Color.parseColor("#3B2A20"));
        c.drawOval(new RectF(250, 240, 650, 480), p);
        return b;
    }

    private static Bitmap noise() {
        Bitmap b = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        Random r = new Random(7);
        for (int i = 0; i < 120; i++) {
            for (int j = 0; j < 160; j++) {
                p.setColor(Color.rgb(r.nextBoolean() ? 0 : 255, r.nextBoolean() ? 0 : 255, r.nextBoolean() ? 0 : 255));
                c.drawRect(i * 4, j * 4, i * 4 + 4, j * 4 + 4, p);
            }
        }
        return b;
    }
}
