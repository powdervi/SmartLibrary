package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.SmartCard;

import java.util.List;

/**
 * /api/cards — mọi thao tác thẻ do Backend điều phối qua CardGateway.
 * Ứng dụng chỉ gửi REST và hiển thị kết quả; không tạo APDU.
 */
public interface CardRepository {
    void list(String query, String filter, RepoCallback<List<SmartCard>> cb);

    void get(String id, RepoCallback<SmartCard> cb);

    void ofReader(String readerId, RepoCallback<SmartCard> cb);

    /** Backend đọc hồ sơ thẻ đang nằm trong đầu đọc ảo. */
    void readInserted(String cardId, RepoCallback<SmartCard> cb);

    /** Trả về mã phiên PIN dùng một lần cho giao dịch ghi. */
    void verifyPin(String cardId, String pin, RepoCallback<String> cb);

    void issue(String cardId, String readerId, String pin, String puk, int years, String photoUri, RepoCallback<LibraryTransaction> cb);

    void changePin(String cardId, String oldPin, String newPin, RepoCallback<LibraryTransaction> cb);

    void verifyPuk(String cardId, String puk, RepoCallback<Boolean> cb);

    void unblock(String cardId, String puk, String newPin, RepoCallback<LibraryTransaction> cb);

    /** Gia hạn đến ngày newExpiry; xác thực bằng PUK do thủ thư nhập. */
    void renew(String cardId, String puk, long newExpiry, RepoCallback<LibraryTransaction> cb);

    void revoke(String cardId, String reason, RepoCallback<LibraryTransaction> cb);

    void updateProfile(String cardId, String pinToken, String name, String faculty, String cohort, RepoCallback<LibraryTransaction> cb);

    void updatePhoto(String cardId, String pinToken, String photoUri, int jpegBytes, RepoCallback<LibraryTransaction> cb);

    /** Dữ liệu bảo vệ trên chip (sách mượn, số dư, nợ, hồ sơ mã hóa) — cần mã phiên PIN. */
    void readProtected(String cardId, String pinToken, RepoCallback<CardProtectedData> cb);
}
