package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

import java.util.Arrays;

/**
 * Bí mật chỉ hiển thị MỘT lần (ví dụ PUK sau khi phát hành thẻ).
 * <ul>
 *   <li>{@link #reveal()} trả giá trị cho tới khi {@link #wipe()}; sau đó luôn trả null.</li>
 *   <li>{@link #toString()} không bao giờ chứa giá trị → an toàn nếu vô tình bị log/debug.</li>
 *   <li>Không Parcelable/Serializable: không đi vào Bundle, SavedState hay đĩa.</li>
 * </ul>
 */
public final class OneTimeSecret {
    private char[] value;

    public OneTimeSecret(char[] value) {
        this.value = value == null ? null : value.clone();
    }

    /** Giá trị để hiển thị; null nếu đã bị xoá. */
    @Nullable
    public synchronized String reveal() {
        return value == null ? null : new String(value);
    }

    /** Xoá vĩnh viễn (ghi đè bộ nhớ). Gọi khi người dùng xác nhận đã lưu, rời màn hình hoặc đóng phiên. */
    public synchronized void wipe() {
        if (value != null) Arrays.fill(value, '\0');
        value = null;
    }

    public synchronized boolean isWiped() { return value == null; }

    @Override
    public String toString() { return "OneTimeSecret[REDACTED]"; }
}
