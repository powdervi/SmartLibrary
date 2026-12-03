package com.smartlibrary.app.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Dữ liệu được bảo vệ trên chip, chỉ trả về sau khi chủ thẻ xác thực PIN
 * (Backend đọc qua CardGateway). Khác với hồ sơ đã đồng bộ vào MySQL.
 */
public class CardProtectedData {
    public SmartCard card;
    public List<BookCopy> books = new ArrayList<>();
    public long readAt;
}
