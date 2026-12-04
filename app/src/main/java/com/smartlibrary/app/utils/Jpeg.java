package com.smartlibrary.app.utils;

import androidx.annotation.Nullable;

/** Kiểm tra JPEG cho ảnh trên chip (APDU Contract §3.7: 1..3072 byte). Java thuần. */
public final class Jpeg {
    public static final int MAX_CHIP_BYTES = 3072;
    /** Payload logic {@code [len:2][jpeg]} chia khối 240 B (P1P2 0000..000C). */
    public static final int BLOCK_BYTES = 240;

    private Jpeg() {}

    /** Bắt đầu {@code FF D8 FF} và kết thúc {@code FF D9} (Contract M3 §4). */
    public static boolean looksLikeJpeg(@Nullable byte[] b) {
        return b != null && b.length >= 5 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF
                && (b[b.length - 2] & 0xFF) == 0xFF && (b[b.length - 1] & 0xFF) == 0xD9;
    }

    /** Ghi được lên chip: JPEG hợp lệ, 1..3072 byte. */
    public static boolean fitsChip(@Nullable byte[] b) { return looksLikeJpeg(b) && b.length <= MAX_CHIP_BYTES; }

    /** Số khối APDU SET_PHOTO cho ảnh {@code n} byte (kèm 2 byte độ dài): 3072 → 13. */
    public static int blocks(int n) { return (n + 2 + BLOCK_BYTES - 1) / BLOCK_BYTES; }
}
