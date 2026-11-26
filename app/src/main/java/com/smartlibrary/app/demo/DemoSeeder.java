package com.smartlibrary.app.demo;

import android.graphics.Color;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CardLogEntry;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.model.TxStatus;
import com.smartlibrary.app.model.TxType;
import com.smartlibrary.app.model.UserAccount;

import java.util.Calendar;

/** Nạp dữ liệu mẫu theo prototype thiết kế. Mốc thời gian tính tương đối so với hiện tại. */
final class DemoSeeder {
    private static final long D = LibraryRules.DAY;

    private DemoSeeder() {}

    static void seed(DemoDataStore db) {
        long now = System.currentTimeMillis();
        accounts(db);
        books(db);
        readers(db);
        cards(db, now);
        loansAndJournal(db, now);
        recon(db, now);
        notices(db, now);
    }

    private static void accounts(DemoDataStore db) {
        UserAccount admin = new UserAccount();
        admin.loginId = DemoCredentials.ADMIN_LOGIN; admin.displayName = "Trần Thu Hương"; admin.role = Role.ADMIN;
        admin.staffCode = "TT-0042"; admin.desk = "Quầy lưu thông · Tầng 1"; admin.shift = "07:30 – 16:30";
        db.accounts.put(admin.loginId, admin);
        UserAccount stu = new UserAccount();
        stu.loginId = DemoCredentials.STUDENT_LOGIN; stu.displayName = "Nguyễn Minh Anh"; stu.role = Role.USER; stu.readerId = "p1";
        db.accounts.put(stu.loginId, stu);
    }

    private static void book(DemoDataStore db, int n, String t, String a, String c, String bg, String fg, int r, int copies, int pages, int year, boolean isNew) {
        Book b = new Book();
        b.id = "b" + n; b.title = t; b.author = a; b.category = c; b.coverBg = Color.parseColor(bg);
        b.coverFg = Color.parseColor(fg); b.rating = r; b.pages = pages; b.year = year; b.isNew = isNew;
        b.isbn = String.format("978-604-%02d-%04d-%d", n, 1000 + n * 37, n % 10);
        b.publisher = c.equals("Văn học") ? "NXB Văn học" : (c.equals("Kinh tế") ? "NXB Kinh tế Quốc dân" : "NXB Giáo dục Việt Nam");
        b.description = description(c);
        db.books.put(b.id, b);
        String[] shelves = {"Kệ A1 · Tầng 2", "Kệ B3 · Tầng 2", "Kệ C2 · Tầng 3", "Kệ C4 · Tầng 3", "Kệ D1 · Tầng 4"};
        for (int i = 1; i <= copies; i++) {
            BookCopy cp = new BookCopy();
            cp.id = String.format("BC-%04d-%02d", n, i);
            cp.bookId = b.id;
            cp.shelf = shelves[(n + i) % shelves.length];
            db.copies.put(cp.id, cp);
        }
    }

    static String description(String c) {
        switch (c) {
            case "Công nghệ": return "Giáo trình nền tảng cho sinh viên ngành Công nghệ thông tin, trình bày các khái niệm cốt lõi kèm ví dụ minh họa và bài tập cuối chương.";
            case "Văn học": return "Tác phẩm kinh điển của văn học Việt Nam, nằm trong danh mục đọc mở rộng do thư viện giới thiệu cho sinh viên.";
            case "Kinh tế": return "Giáo trình cơ sở khối ngành Kinh tế, gồm lý thuyết, mô hình và bài tập tình huống.";
            default: return "Giáo trình đại cương dành cho sinh viên năm nhất các ngành kỹ thuật.";
        }
    }

    private static void books(DemoDataStore db) {
        book(db, 1, "Cấu trúc dữ liệu và Giải thuật", "Đỗ Xuân Lôi", "Công nghệ", "#1F4E5F", "#F2D06B", 5, 6, 384, 2019, false);
        book(db, 2, "Mạng máy tính", "Nguyễn Thúc Hải", "Công nghệ", "#E4572E", "#FFF4E8", 4, 5, 412, 2020, true);
        book(db, 3, "Số đỏ", "Vũ Trọng Phụng", "Văn học", "#B83A3A", "#FCE9D6", 5, 4, 236, 2016, false);
        book(db, 4, "Dế Mèn phiêu lưu ký", "Tô Hoài", "Văn học", "#7FB069", "#1E3A1E", 5, 6, 180, 2018, true);
        book(db, 5, "Nhập môn Trí tuệ nhân tạo", "Từ Minh Phương", "Công nghệ", "#2D2A4A", "#8FE3CF", 4, 3, 298, 2022, false);
        book(db, 6, "Kinh tế học vi mô", "Lê Bảo Lâm", "Kinh tế", "#F2E8CF", "#8C2F39", 3, 4, 320, 2017, true);
        book(db, 7, "Tắt đèn", "Ngô Tất Tố", "Văn học", "#3B3B3B", "#F5C16C", 4, 3, 164, 2015, false);
        book(db, 8, "Lập trình Java căn bản", "Phạm Văn Ất", "Công nghệ", "#F6AE2D", "#2B2B2B", 4, 8, 450, 2021, true);
        book(db, 9, "Truyện Kiều", "Nguyễn Du", "Văn học", "#8E5572", "#F7E1D7", 5, 2, 256, 2014, false);
        book(db, 10, "Vật lý đại cương", "Lương Duyên Bình", "Khoa học", "#33658A", "#FFFFFF", 3, 7, 360, 2019, true);
        book(db, 11, "Hệ điều hành", "Hà Quang Thụy", "Công nghệ", "#0B3954", "#BFD7EA", 4, 4, 340, 2020, false);
        book(db, 12, "Giải tích 1", "Nguyễn Đình Trí", "Khoa học", "#5E548E", "#F0E6EF", 4, 6, 410, 2018, false);
        book(db, 13, "Nguyên lý kế toán", "Võ Văn Nhị", "Kinh tế", "#2A9D8F", "#FFFFFF", 3, 3, 280, 2021, false);
        book(db, 14, "Lão Hạc", "Nam Cao", "Văn học", "#6D4C3D", "#F4E1C1", 5, 3, 120, 2017, false);
        book(db, 15, "Hóa học đại cương", "Nguyễn Đức Chung", "Khoa học", "#E76F51", "#FFF8F0", 3, 4, 300, 2016, false);
    }

    private static void reader(DemoDataStore db, String id, String name, String code, String fac, String cohort, String phone) {
        Reader r = new Reader();
        r.id = id; r.fullName = name; r.studentCode = code; r.faculty = fac; r.cohort = cohort; r.phone = phone;
        r.email = code + "@sv.smartlib.edu.vn";
        db.readers.put(id, r);
    }

    private static void readers(DemoDataStore db) {
        reader(db, "p1", "Nguyễn Minh Anh", "20215123", "Công nghệ thông tin", "K66 · 2021–2026", "0912345678");
        reader(db, "p2", "Trần Quốc Bảo", "20214077", "Điện tử viễn thông", "K66 · 2021–2026", "0987654321");
        reader(db, "p3", "Lê Thu Hà", "20226310", "Kinh tế", "K67 · 2022–2027", "0903112233");
        reader(db, "p4", "Phạm Đức Long", "20219402", "Cơ khí", "K66 · 2021–2026", "0934556677");
        reader(db, "p5", "Hoàng Gia Huy", "20213388", "Công nghệ thông tin", "K66 · 2021–2026", "0978123456");
        reader(db, "p6", "Vũ Thị Mai", "20205561", "Ngoại ngữ", "K65 · 2020–2025", "0961234567");
        reader(db, "p7", "Đặng Văn Nam", "20217720", "Toán tin", "K66 · 2021–2026", "0945678912");
        reader(db, "p8", "Ngô Thanh Tùng", "20231145", "Công nghệ thông tin", "K68 · 2023–2028", "0923456789");
        reader(db, "p9", "Bùi Khánh Linh", "20230982", "Kinh tế", "K68 · 2023–2028", "0916789012");
    }

    private static long date(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, 12, 0, 0);
        return c.getTimeInMillis();
    }

    private static SmartCard card(DemoDataStore db, String id, String no, String readerId, CardStatus st, long bal, long debt, int counter) {
        SmartCard c = new SmartCard();
        c.id = id; c.cardNo = no; c.status = st; c.balance = bal; c.debt = debt; c.counter = counter; c.journalCounter = counter;
        c.pinHash = Hashing.hash(id, DemoCredentials.DEMO_PIN);
        c.pukHash = Hashing.hash(id, DemoCredentials.DEMO_PUK);
        if (readerId != null) {
            Reader r = db.readers.get(readerId);
            c.readerId = readerId; c.holderName = r.fullName; c.studentCode = r.studentCode; c.faculty = r.faculty; c.cohort = r.cohort;
            r.cardId = id;
        }
        db.cards.put(id, c);
        return c;
    }

    private static void cards(DemoDataStore db, long now) {
        SmartCard c1 = card(db, "c1", "SLC-0821-4471", "p1", CardStatus.ACTIVE, 186_000, 4_000, 127);
        c1.issuedAt = date(2025, 9, 5); c1.expiresAt = date(2027, 8, 31);
        SmartCard c2 = card(db, "c2", "SLC-0733-1029", "p2", CardStatus.ACTIVE, 40_000, 62_000, 931);
        c2.issuedAt = date(2024, 9, 10); c2.expiresAt = date(2027, 6, 30); c2.pinTriesLeft = 2;
        c2.counter = 932; // lệch bộ đếm so với nhật ký
        SmartCard c3 = card(db, "c3", "SLC-0912-5530", "p3", CardStatus.PIN_BLOCKED, 95_000, 0, 58);
        c3.issuedAt = date(2025, 9, 12); c3.expiresAt = date(2028, 8, 31); c3.pinTriesLeft = 0;
        SmartCard c4 = card(db, "c4", "SLC-0650-2284", "p4", CardStatus.ACTIVE, 0, 0, 12);
        c4.issuedAt = date(2024, 9, 3); c4.expiresAt = date(2027, 8, 31); c4.simulateNoResponse = true;
        SmartCard c5 = card(db, "c5", "SLC-0544-7812", "p5", CardStatus.ACTIVE, 120_000, 0, 204);
        c5.issuedAt = date(2024, 9, 8); c5.expiresAt = date(2027, 8, 31);
        SmartCard c6 = card(db, "c6", "SLC-0402-3317", "p6", CardStatus.EXPIRED, 40_000, 0, 311);
        c6.issuedAt = date(2022, 9, 6); c6.expiresAt = now - 20 * D;
        SmartCard c7 = card(db, "c7", "SLC-0388-9046", "p7", CardStatus.REVOKED, 0, 0, 77);
        c7.issuedAt = date(2023, 9, 6); c7.expiresAt = date(2027, 8, 31); c7.revokeReason = "Mất thẻ";
        card(db, "c8", "SLC-1125-0193", null, CardStatus.UNISSUED, 0, 0, 0);
        card(db, "c9", "SLC-1125-0194", null, CardStatus.UNISSUED, 0, 0, 0);
        for (SmartCard c : db.cards.values()) c.lastSyncAt = now - 2 * 60 * 60 * 1000;
    }

    private static Loan loan(DemoDataStore db, String card, String copyId, long borrowedAt, long returnedAt) {
        SmartCard c = db.cards.get(card);
        BookCopy cp = db.copies.get(copyId);
        Book b = db.books.get(cp.bookId);
        Loan l = new Loan();
        l.id = db.nextId("L");
        l.copyId = copyId; l.bookId = b.id; l.readerId = c.readerId; l.cardId = card; l.readerName = c.holderName;
        l.bookTitle = b.title; l.bookAuthor = b.author; l.coverBg = b.coverBg; l.coverFg = b.coverFg;
        l.borrowedAt = borrowedAt; l.dueAt = borrowedAt + LibraryRules.LOAN_DAYS * D; l.returnedAt = returnedAt;
        if (returnedAt == 0) {
            cp.status = CopyStatus.BORROWED; cp.loanId = l.id;
            c.borrowedCopies.add(copyId);
        } else {
            int od = LibraryRules.overdueDays(l.dueAt, returnedAt);
            l.fine = LibraryRules.fineForDays(od);
            l.fineToDebt = l.fine;
        }
        db.loans.put(l.id, l);
        return l;
    }

    private static LibraryTransaction tx(DemoDataStore db, String card, TxType type, long amount, long time, String detail, Loan l, TxStatus st) {
        SmartCard c = db.cards.get(card);
        LibraryTransaction t = new LibraryTransaction();
        t.id = db.nextTxId(); t.type = type; t.status = st; t.cardId = card; t.cardNo = c.cardNo; t.readerId = c.readerId;
        t.readerName = c.holderName; t.amount = amount; t.time = time; t.detail = detail; t.operator = "Trần Thu Hương";
        t.balanceAfter = c.balance; t.balanceBefore = c.balance; t.debtAfter = c.debt; t.debtBefore = c.debt;
        if (l != null) {
            t.bookTitle = l.bookTitle; t.copyId = l.copyId; t.loanId = l.id; t.dueAt = l.dueAt;
            t.fine = l.fine; t.fineToDebt = l.fineToDebt;
            if (type == TxType.BORROW) l.borrowTxId = t.id; else l.returnTxId = t.id;
        }
        db.journal.add(0, t);
        return t;
    }

    /** Ghi các bản ghi lịch sử trên chip tương ứng nhật ký (cũ → mới). */
    private static void log(SmartCard c, LibraryTransaction t, int counter) {
        t.counterAfter = counter; t.counterBefore = counter - 1;
        c.history.add(0, new CardLogEntry(counter, t.type, t.amount, t.time, t.id));
        while (c.history.size() > LibraryRules.MAX_CARD_HISTORY) c.history.remove(c.history.size() - 1);
    }

    private static void loansAndJournal(DemoDataStore db, long now) {
        db.setTxSeq(121);
        SmartCard c1 = db.cards.get("c1");
        // Lịch sử đã trả của Minh Anh
        Loan h1 = loan(db, "c1", "BC-0009-01", now - 84 * D, now - 74 * D);
        Loan h2 = loan(db, "c1", "BC-0002-02", now - 70 * D, now - 57 * D);
        Loan h3 = loan(db, "c1", "BC-0004-03", now - 55 * D, now - 42 * D);
        Loan h4 = loan(db, "c1", "BC-0007-01", now - 38 * D, now - 22 * D - 3 * 60 * 60 * 1000);
        h1.returnTxId = h2.returnTxId = h3.returnTxId = null;
        LibraryTransaction t122 = tx(db, "c1", TxType.TOP_UP, 150_000, now - 24 * D, "Nạp tại quầy", null, TxStatus.SUCCESS);
        log(c1, t122, 123);
        LibraryTransaction t123 = tx(db, "c1", TxType.RETURN, 0, h4.returnedAt, "Tắt đèn · trễ " + LibraryRules.overdueDays(h4.dueAt, h4.returnedAt) + " ngày", h4, TxStatus.SUCCESS);
        log(c1, t123, 124);
        // Đang mượn
        Loan l1 = loan(db, "c1", "BC-0003-02", now - 12 * D, 0);
        LibraryTransaction t124 = tx(db, "c1", TxType.BORROW, 0, l1.borrowedAt, l1.copyId + " · " + l1.bookTitle, l1, TxStatus.SUCCESS);
        log(c1, t124, 125);
        // Giao dịch thanh toán phạt không nhận được phản hồi từ thẻ → chờ đối soát
        LibraryTransaction t125 = tx(db, "c1", TxType.PAY_FINE, 2_000, now - 10 * D, "Phạt quá hạn · Tắt đèn", null, TxStatus.PENDING);
        t125.counterBefore = 125; t125.counterAfter = 126;
        t125.note = "Hết thời gian chờ phản hồi từ CardGateway. Kết quả chưa xác định.";
        Loan l2 = loan(db, "c1", "BC-0001-03", now - 7 * D, 0);
        LibraryTransaction t126 = tx(db, "c1", TxType.BORROW, 0, l2.borrowedAt, l2.copyId + " · " + l2.bookTitle, l2, TxStatus.SUCCESS);
        log(c1, t126, 126);
        Loan l3 = loan(db, "c1", "BC-0005-01", now - 4 * D, 0);
        LibraryTransaction t127 = tx(db, "c1", TxType.BORROW, 0, l3.borrowedAt, l3.copyId + " · " + l3.bookTitle, l3, TxStatus.SUCCESS);
        log(c1, t127, 127);

        // Trần Quốc Bảo: 1 sách quá hạn 6 ngày 10 giờ, nợ 62.000đ
        SmartCard c2 = db.cards.get("c2");
        Loan b1 = loan(db, "c2", "BC-0007-02", now - 20 * D - 10 * 60 * 60 * 1000, 0);
        LibraryTransaction tb1 = tx(db, "c2", TxType.BORROW, 0, b1.borrowedAt, b1.copyId + " · " + b1.bookTitle, b1, TxStatus.SUCCESS);
        log(c2, tb1, 930);
        Loan b2 = loan(db, "c2", "BC-0010-01", now - 5 * D, 0);
        LibraryTransaction tb2 = tx(db, "c2", TxType.BORROW, 0, b2.borrowedAt, b2.copyId + " · " + b2.bookTitle, b2, TxStatus.SUCCESS);
        log(c2, tb2, 931);
        // Lê Thu Hà
        SmartCard c3 = db.cards.get("c3");
        Loan hl = loan(db, "c3", "BC-0004-01", now - 3 * D, 0);
        log(c3, tx(db, "c3", TxType.BORROW, 0, hl.borrowedAt, hl.copyId + " · " + hl.bookTitle, hl, TxStatus.SUCCESS), 58);
        // Hoàng Gia Huy: đủ 5 cuốn
        SmartCard c5 = db.cards.get("c5");
        String[] five = {"BC-0008-01", "BC-0011-01", "BC-0012-01", "BC-0013-01", "BC-0002-03"};
        int counter = 199;
        for (int i = 0; i < five.length; i++) {
            Loan l = loan(db, "c5", five[i], now - (9 - i) * D, 0);
            log(c5, tx(db, "c5", TxType.BORROW, 0, l.borrowedAt, l.copyId + " · " + l.bookTitle, l, TxStatus.SUCCESS), ++counter);
        }
        log(c5, tx(db, "c5", TxType.TOP_UP, 100_000, now - 2 * D, "Nạp tại quầy", null, TxStatus.SUCCESS), 204);
        // Vũ Thị Mai (thẻ hết hạn)
        log(db.cards.get("c6"), tx(db, "c6", TxType.TOP_UP, 40_000, now - 60 * D, "Nạp tại quầy", null, TxStatus.SUCCESS), 311);
        // Đặng Văn Nam
        LibraryTransaction rv = tx(db, "c7", TxType.REVOKE, 0, now - 15 * D, "Thu hồi · lý do: Mất thẻ", null, TxStatus.SUCCESS);
        rv.counterBefore = rv.counterAfter = 77;
    }

    private static void recon(DemoDataStore db, long now) {
        SmartCard c2 = db.cards.get("c2");
        ReconIssue r1 = new ReconIssue();
        r1.id = "r1"; r1.kind = ReconIssue.Kind.COUNTER_MISMATCH; r1.cardId = "c2"; r1.cardNo = c2.cardNo;
        r1.readerName = c2.holderName; r1.txId = "#0931"; r1.txType = TxType.TOP_UP;
        r1.journalCounter = c2.journalCounter; r1.cardCounter = c2.counter;
        r1.journalBalance = 40_000; r1.cardBalance = 60_000; r1.detectedAt = now - 26 * 60 * 60 * 1000;
        r1.timeline.add("Phát hiện khi đọc thẻ: bộ đếm trên thẻ 0932, nhật ký 0931");
        db.issues.put(r1.id, r1);

        SmartCard c1 = db.cards.get("c1");
        ReconIssue r2 = new ReconIssue();
        r2.id = "r2"; r2.kind = ReconIssue.Kind.UNKNOWN_RESULT; r2.cardId = "c1"; r2.cardNo = c1.cardNo;
        r2.readerName = c1.holderName; r2.txId = "#0125"; r2.txType = TxType.PAY_FINE;
        r2.journalCounter = 126; r2.journalBalance = 184_000; r2.detectedAt = now - 10 * D;
        r2.timeline.add("Gửi lệnh thanh toán phạt 2.000đ tới CardGateway");
        r2.timeline.add("Hết thời gian chờ phản hồi — đánh dấu chờ đối soát");
        db.issues.put(r2.id, r2);
    }

    private static void notices(DemoDataStore db, long now) {
        notice(db, "Giao dịch #0931 lệch bộ đếm", "Bộ đếm trên thẻ 0932, nhật ký 0931 · thẻ SLC-0733-1029", now - 26 * 60 * 60 * 1000, "error", null, "r1");
        notice(db, "Sách quá hạn", "Trần Quốc Bảo · Tắt đèn quá hạn hơn 6 ngày", now - 3 * 60 * 60 * 1000, "warning", "c2", null);
        notice(db, "Thẻ SLC-0912-5530 bị khóa PIN", "Lê Thu Hà · cần mở khóa bằng PUK", now - 5 * 60 * 60 * 1000, "error", "c3", null);
        notice(db, "Thẻ SLC-0402-3317 đã hết hạn", "Vũ Thị Mai · cần gia hạn để tiếp tục mượn", now - 2 * D, "info", "c6", null);
    }

    private static void notice(DemoDataStore db, String t, String b, long time, String level, String card, String issue) {
        Notice n = new Notice();
        n.id = db.nextId("N"); n.title = t; n.body = b; n.time = time; n.level = level; n.targetCardId = card; n.targetIssueId = issue;
        db.notices.add(n);
    }
}
