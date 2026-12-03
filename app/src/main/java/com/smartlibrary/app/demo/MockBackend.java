package com.smartlibrary.app.demo;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CardLogEntry;
import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.Eligibility;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.ReturnQuote;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.model.TxStatus;
import com.smartlibrary.app.model.TxType;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Mô phỏng Backend Spring Boot: nghiệp vụ thư viện + điều phối CardGateway.
 * Android không tạo/parse APDU — mọi thao tác thẻ được Backend "thực hiện" tại đây.
 * Mọi hàm đọc trả về bản sao, giống dữ liệu JSON được giải mã từ REST.
 */
public final class MockBackend {
    private static final long TOKEN_TTL = 2 * 60 * 1000;
    private static MockBackend instance;

    private final DemoDataStore db = DemoDataStore.get();
    /** cardId → (token, hạn dùng). Mỗi token dùng cho đúng một giao dịch ghi. */
    private final Map<String, String[]> pinSessions = new HashMap<>();

    private MockBackend() {}

    public static synchronized MockBackend get() {
        if (instance == null) instance = new MockBackend();
        return instance;
    }

    private static long now() { return System.currentTimeMillis(); }

    // ============================== Auth ==============================

    public Result<UserAccount> login(String loginId, String password, Role role) {
        UserAccount a = db.accounts.get(loginId == null ? "" : loginId.trim());
        if (a == null || !DemoCredentials.DEMO_PASSWORD.equals(password)) {
            return Result.fail(Result.LOGIN, "Mã đăng nhập hoặc mật khẩu không đúng.");
        }
        if (a.role != role) return Result.fail(Result.LOGIN, "Tài khoản không thuộc vai trò đã chọn.");
        return Result.ok(a.copy());
    }

    // ============================== Reads ==============================

    private SmartCard fill(SmartCard c) {
        refreshExpiry(c);
        return c.copy();
    }

    private void refreshExpiry(SmartCard c) {
        if (c.status == CardStatus.ACTIVE && c.expiresAt > 0 && c.expiresAt < now()) c.status = CardStatus.EXPIRED;
    }

    private static boolean match(String q, String... fields) {
        if (q == null || q.trim().isEmpty()) return true;
        String needle = Fmt.fold(q);
        for (String f : fields) if (f != null && Fmt.fold(f).contains(needle)) return true;
        return false;
    }

    /** filter: all | ACTIVE | PIN_BLOCKED | EXPIRED | REVOKED | UNISSUED */
    public Result<List<SmartCard>> listCards(String query, String filter) {
        List<SmartCard> out = new ArrayList<>();
        for (SmartCard c : db.cards.values()) {
            refreshExpiry(c);
            boolean f = filter == null || "all".equals(filter) || c.status.name().equals(filter)
                    || ("REVOKED".equals(filter) && c.status == CardStatus.CANCELLED);
            if (f && match(query, c.cardNo, c.holderName, c.studentCode)) out.add(c.copy());
        }
        return Result.ok(out);
    }

    public Result<SmartCard> getCard(String id) {
        SmartCard c = db.cards.get(id);
        return c == null ? Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.") : Result.ok(fill(c));
    }

    public Result<SmartCard> cardOfReader(String readerId) {
        Reader r = db.readers.get(readerId);
        if (r == null || r.cardId == null) return Result.fail(Result.NOT_FOUND, "Bạn đọc chưa có thẻ.");
        return getCard(r.cardId);
    }

    /** Backend yêu cầu CardGateway đọc hồ sơ thẻ đang cắm trong đầu đọc ảo. */
    public Result<SmartCard> readInsertedCard(String id) {
        SmartCard c = db.cards.get(id);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (c.simulateNoResponse) {
            return Result.fail(Result.NO_RESPONSE, "Thẻ " + c.cardNo + " không phản hồi qua CardGateway. Kiểm tra lại thẻ và thử kết nối lại.");
        }
        c.lastSyncAt = now();
        return Result.ok(fill(c));
    }

    /** Đọc dữ liệu bảo vệ trên chip: cần mã phiên PIN, mã bị tiêu thụ ngay. */
    public Result<CardProtectedData> readProtectedData(String cardId, String token) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (c.simulateNoResponse) return Result.fail(Result.NO_RESPONSE, "Thẻ " + c.cardNo + " không phản hồi qua CardGateway.");
        if (!consumeToken(c.id, token)) return Result.fail(Result.AUTH_REQUIRED, "Phiên xác thực PIN đã hết hạn. Vui lòng nhập lại PIN.");
        CardProtectedData d = new CardProtectedData();
        d.card = fill(c);
        for (String id : c.borrowedCopies) {
            BookCopy cp = db.copies.get(id);
            if (cp != null) d.books.add(fill(cp));
        }
        d.readAt = now();
        c.lastSyncAt = d.readAt;
        return Result.ok(d);
    }

    private Reader fill(Reader r) {
        Reader o = r.copy();
        if (r.cardId != null) {
            SmartCard c = db.cards.get(r.cardId);
            refreshExpiry(c);
            o.cardStatus = c.status; o.debt = c.debt;
        }
        o.activeLoans = activeLoansOf(r.id).size();
        return o;
    }

    /** filter: all | card | nocard */
    public Result<List<Reader>> listReaders(String query, String filter) {
        List<Reader> out = new ArrayList<>();
        for (Reader r : db.readers.values()) {
            boolean f = filter == null || "all".equals(filter) || ("card".equals(filter) && r.cardId != null)
                    || ("nocard".equals(filter) && r.cardId == null);
            if (f && match(query, r.fullName, r.studentCode, r.cardId == null ? null : db.cards.get(r.cardId).cardNo)) out.add(fill(r));
        }
        return Result.ok(out);
    }

    public Result<Reader> getReader(String id) {
        Reader r = db.readers.get(id);
        return r == null ? Result.fail(Result.NOT_FOUND, "Không tìm thấy bạn đọc.") : Result.ok(fill(r));
    }

    public Result<Reader> saveReader(Reader in) {
        if (in.fullName == null || in.fullName.trim().length() < 2) return Result.fail(Result.INVALID, "Họ tên không hợp lệ.");
        if (in.studentCode == null || !in.studentCode.matches("\\d{8}")) return Result.fail(Result.INVALID, "MSSV gồm 8 chữ số.");
        for (Reader r : db.readers.values()) {
            if (r.studentCode.equals(in.studentCode) && !r.id.equals(in.id)) return Result.fail(Result.INVALID, "MSSV đã tồn tại.");
        }
        Reader target = in.id == null ? null : db.readers.get(in.id);
        if (target == null) {
            target = new Reader();
            target.id = db.nextId("p");
            db.readers.put(target.id, target);
        }
        target.fullName = in.fullName.trim(); target.studentCode = in.studentCode; target.email = in.email;
        target.phone = in.phone; target.faculty = in.faculty; target.cohort = in.cohort;
        db.notifyChanged();
        return Result.ok(fill(target));
    }

    private Book fill(Book b) {
        Book o = b.copy();
        int total = 0, avail = 0;
        for (BookCopy c : db.copies.values()) {
            if (!c.bookId.equals(b.id)) continue;
            total++;
            if (c.status == CopyStatus.AVAILABLE) avail++;
        }
        o.totalCopies = total; o.availableCopies = avail;
        return o;
    }

    public Result<List<Book>> listBooks(String query, String category) {
        List<Book> out = new ArrayList<>();
        for (Book b : db.books.values()) {
            boolean cat = category == null || "Tất cả".equals(category) || b.category.equals(category);
            if (cat && match(query, b.title, b.author, b.isbn)) out.add(fill(b));
        }
        return Result.ok(out);
    }

    public Result<Book> getBook(String id) {
        Book b = db.books.get(id);
        return b == null ? Result.fail(Result.NOT_FOUND, "Không tìm thấy sách.") : Result.ok(fill(b));
    }

    public Result<Book> saveBook(Book in, int initialCopies) {
        if (in.title == null || in.title.trim().isEmpty()) return Result.fail(Result.INVALID, "Nhập tên sách.");
        if (in.author == null || in.author.trim().isEmpty()) return Result.fail(Result.INVALID, "Nhập tác giả.");
        if (in.category == null) return Result.fail(Result.INVALID, "Chọn thể loại.");
        Book target = in.id == null ? null : db.books.get(in.id);
        boolean created = target == null;
        if (created) {
            target = new Book();
            target.id = "b" + (db.books.size() + 1);
            while (db.books.containsKey(target.id)) target.id = target.id + "x";
            target.coverBg = in.coverBg; target.coverFg = in.coverFg; target.rating = 4; target.isNew = true;
            db.books.put(target.id, target);
        }
        target.title = in.title.trim(); target.author = in.author.trim(); target.category = in.category;
        target.isbn = in.isbn; target.publisher = in.publisher; target.year = in.year; target.pages = in.pages;
        target.description = in.description == null || in.description.isEmpty() ? DemoSeeder.description(in.category) : in.description;
        if (created) for (int i = 0; i < initialCopies; i++) newCopy(target.id, "Kệ mới · Tầng 1");
        db.notifyChanged();
        return Result.ok(fill(target));
    }

    private BookCopy fill(BookCopy c) {
        BookCopy o = c.copy();
        Book b = db.books.get(c.bookId);
        o.bookTitle = b.title; o.bookAuthor = b.author; o.coverBg = b.coverBg; o.coverFg = b.coverFg;
        return o;
    }

    public Result<List<BookCopy>> listCopies(String bookId) {
        List<BookCopy> out = new ArrayList<>();
        for (BookCopy c : db.copies.values()) if (c.bookId.equals(bookId)) out.add(fill(c));
        return Result.ok(out);
    }

    public Result<List<BookCopy>> listBorrowableCopies(String query) {
        List<BookCopy> out = new ArrayList<>();
        for (BookCopy c : db.copies.values()) {
            Book b = db.books.get(c.bookId);
            if (match(query, c.id, b.title, b.author)) out.add(fill(c));
        }
        // Bản sẵn sàng lên trước
        List<BookCopy> sorted = new ArrayList<>();
        for (BookCopy c : out) if (c.status == CopyStatus.AVAILABLE) sorted.add(c);
        for (BookCopy c : out) if (c.status != CopyStatus.AVAILABLE) sorted.add(c);
        return Result.ok(sorted);
    }

    private BookCopy newCopy(String bookId, String shelf) {
        int n = 1;
        String num = bookId.replaceAll("\\D", "");
        int bookNo = num.isEmpty() ? 99 : Integer.parseInt(num);
        String id;
        do { id = String.format(Locale.US, "BC-%04d-%02d", bookNo, n++); } while (db.copies.containsKey(id));
        BookCopy c = new BookCopy();
        c.id = id; c.bookId = bookId; c.shelf = shelf;
        db.copies.put(id, c);
        return c;
    }

    public String previewNextCopyId(String bookId) {
        int n = 1;
        String num = bookId.replaceAll("\\D", "");
        int bookNo = num.isEmpty() ? 99 : Integer.parseInt(num);
        String id;
        do { id = String.format(Locale.US, "BC-%04d-%02d", bookNo, n++); } while (db.copies.containsKey(id));
        return id;
    }

    public Result<BookCopy> saveCopy(String bookId, String copyId, String shelf, CopyStatus status) {
        if (shelf == null || shelf.trim().length() < 3) return Result.fail(Result.INVALID, "Nhập vị trí kệ.");
        BookCopy c = copyId == null ? null : db.copies.get(copyId);
        if (c == null) c = newCopy(bookId, shelf.trim());
        if (c.status == CopyStatus.BORROWED && status != CopyStatus.BORROWED) {
            return Result.fail(Result.INVALID, "Bản sao đang được mượn — chỉ thay đổi tình trạng sau khi trả.");
        }
        if (status == CopyStatus.BORROWED && c.status != CopyStatus.BORROWED) {
            return Result.fail(Result.INVALID, "Không thể đặt trạng thái \"Đang mượn\" thủ công.");
        }
        c.shelf = shelf.trim(); c.status = status;
        db.notifyChanged();
        return Result.ok(fill(c));
    }

    private List<Loan> activeLoansOf(String readerId) {
        List<Loan> out = new ArrayList<>();
        for (Loan l : db.loans.values()) if (l.isActive() && readerId.equals(l.readerId)) out.add(l);
        return out;
    }

    private List<Loan> activeLoansOfCard(String cardId) {
        List<Loan> out = new ArrayList<>();
        for (Loan l : db.loans.values()) if (l.isActive() && cardId.equals(l.cardId)) out.add(l);
        return out;
    }

    /** filter: all | overdue | soon */
    public Result<List<Loan>> listActiveLoans(String filter) {
        long now = now();
        List<Loan> out = new ArrayList<>();
        for (Loan l : db.loans.values()) {
            if (!l.isActive()) continue;
            boolean f = filter == null || "all".equals(filter)
                    || ("overdue".equals(filter) && l.isOverdue(now))
                    || ("soon".equals(filter) && !l.isOverdue(now) && l.dueAt - now <= 3 * LibraryRules.DAY);
            if (f) out.add(l.copy());
        }
        out.sort((a, b) -> Long.compare(a.dueAt, b.dueAt));
        return Result.ok(out);
    }

    public Result<List<Loan>> loansOfReader(String readerId, boolean active) {
        List<Loan> out = new ArrayList<>();
        for (Loan l : db.loans.values()) if (readerId.equals(l.readerId) && l.isActive() == active) out.add(l.copy());
        if (active) out.sort((a, b) -> Long.compare(a.dueAt, b.dueAt));
        else out.sort((a, b) -> Long.compare(b.returnedAt, a.returnedAt));
        return Result.ok(out);
    }

    public Result<List<Loan>> loansOfCard(String cardId) {
        List<Loan> out = new ArrayList<>();
        for (Loan l : activeLoansOfCard(cardId)) out.add(l.copy());
        return Result.ok(out);
    }

    public Result<Loan> getLoan(String id) {
        Loan l = db.loans.get(id);
        return l == null ? Result.fail(Result.NOT_FOUND, "Không tìm thấy lượt mượn.") : Result.ok(l.copy());
    }

    /** typeGroup: all | loan | money | card | pending; readerId == null → toàn bộ. */
    public Result<List<LibraryTransaction>> journal(String typeGroup, String readerId) {
        List<LibraryTransaction> out = new ArrayList<>();
        for (LibraryTransaction t : db.journal) {
            if (readerId != null && !readerId.equals(t.readerId)) continue;
            boolean f;
            switch (typeGroup == null ? "all" : typeGroup) {
                case "loan": f = t.type == TxType.BORROW || t.type == TxType.RETURN; break;
                case "money": f = t.type == TxType.TOP_UP || t.type == TxType.PAY_FINE; break;
                case "card": f = !(t.type == TxType.BORROW || t.type == TxType.RETURN || t.type == TxType.TOP_UP || t.type == TxType.PAY_FINE); break;
                case "pending": f = t.status == TxStatus.PENDING; break;
                default: f = true;
            }
            if (f) out.add(t.copy());
        }
        return Result.ok(out);
    }

    public Result<LibraryTransaction> getTx(String id) {
        for (LibraryTransaction t : db.journal) if (t.id.equals(id)) return Result.ok(t.copy());
        return Result.fail(Result.NOT_FOUND, "Không tìm thấy giao dịch.");
    }

    public Result<List<ReconIssue>> listIssues() {
        List<ReconIssue> out = new ArrayList<>();
        for (ReconIssue r : db.issues.values()) out.add(r.copy());
        return Result.ok(out);
    }

    public Result<ReconIssue> getIssue(String id) {
        ReconIssue r = db.issues.get(id);
        return r == null ? Result.fail(Result.NOT_FOUND, "Không tìm thấy bản ghi đối soát.") : Result.ok(r.copy());
    }

    public Result<List<Notice>> notices() {
        List<Notice> out = new ArrayList<>();
        for (Notice n : db.notices) out.add(n.copy());
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return Result.ok(out);
    }

    public Result<Boolean> markNoticesRead() {
        for (Notice n : db.notices) n.read = true;
        db.notifyChanged();
        return Result.ok(true);
    }

    public Result<DashboardStats> stats() {
        long now = now();
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0);
        long dayStart = cal.getTimeInMillis();
        DashboardStats s = new DashboardStats();
        for (Loan l : db.loans.values()) {
            if (l.isActive()) { s.activeLoans++; if (l.isOverdue(now)) s.overdueLoans++; }
            if (l.borrowedAt >= dayStart) s.borrowsToday++;
        }
        for (ReconIssue r : db.issues.values()) {
            if (r.status == ReconIssue.Status.OPEN || r.status == ReconIssue.Status.STILL_MISMATCH) s.reconOpen++;
        }
        for (SmartCard c : db.cards.values()) {
            refreshExpiry(c);
            if (c.status == CardStatus.ACTIVE) s.activeCards++;
            if (c.status == CardStatus.PIN_BLOCKED) s.blockedCards++;
            s.totalBalance += c.balance; s.totalDebt += c.debt;
        }
        for (LibraryTransaction t : db.journal) {
            if (t.time < dayStart || t.status != TxStatus.SUCCESS) continue;
            if (t.type == TxType.TOP_UP) s.topUpToday += t.amount;
            if (t.type == TxType.PAY_FINE) s.finesToday += t.amount;
        }
        s.readers = db.readers.size();
        s.titles = db.books.size();
        return Result.ok(s);
    }

    public Result<Eligibility> checkEligibility(String cardId) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        refreshExpiry(c);
        return Result.ok(LibraryRules.checkBorrow(c, activeLoansOfCard(cardId), now()));
    }

    public Result<ReturnQuote> quoteReturn(String loanId) {
        Loan l = db.loans.get(loanId);
        if (l == null || !l.isActive()) return Result.fail(Result.NOT_FOUND, "Lượt mượn không còn hoạt động.");
        SmartCard c = db.cards.get(l.cardId);
        return Result.ok(quote(l, c, now()));
    }

    private ReturnQuote quote(Loan l, SmartCard c, long at) {
        ReturnQuote q = new ReturnQuote();
        q.loan = l.copy(); q.returnAt = at;
        q.overdueMillis = Math.max(0, at - l.dueAt);
        q.overdueDays = LibraryRules.overdueDays(l.dueAt, at);
        q.fine = LibraryRules.fineForDays(q.overdueDays);
        long[] s = LibraryRules.settleFine(q.fine, c.balance);
        q.fromBalance = s[0]; q.toDebt = s[1];
        q.balanceBefore = c.balance; q.balanceAfter = c.balance - s[0];
        q.debtBefore = c.debt; q.debtAfter = c.debt + s[1];
        return q;
    }

    // ============================== PIN ==============================

    private Result<Void> cardUsable(SmartCard c) {
        switch (c.status) {
            case UNISSUED: return Result.fail(Result.CARD_STATE, "Thẻ chưa được phát hành.");
            case REVOKED: return Result.fail(Result.CARD_STATE, "Thẻ đã bị thu hồi. Không thể thực hiện giao dịch.");
            case CANCELLED: return Result.fail(Result.CARD_STATE, "Thẻ đã bị hủy do nhập sai PUK 5 lần.");
            case PIN_BLOCKED: return Result.fail(Result.PIN_BLOCKED, "PIN đã bị khóa. Mở khóa bằng PUK trước khi thực hiện thao tác ghi.");
            default: return Result.ok(null);
        }
    }

    /** Kiểm tra PIN, quản lý số lần thử. Trả về null nếu đúng. */
    private Result<String> checkPin(SmartCard c, String pin) {
        Result<Void> u = cardUsable(c);
        if (!u.isOk()) return Result.fail(u.code, u.message);
        if (!LibraryRules.isValidPin(pin)) return Result.fail(Result.INVALID, "PIN gồm 4–6 chữ số.");
        if (!Hashing.matches(c.id, pin, c.pinHash)) {
            c.pinTriesLeft = Math.max(0, c.pinTriesLeft - 1);
            if (c.pinTriesLeft == 0) {
                c.status = CardStatus.PIN_BLOCKED;
                db.notifyChanged();
                return Result.fail(Result.PIN_BLOCKED, "Nhập sai PIN 3 lần. Thẻ đã bị khóa PIN.", 0);
            }
            db.notifyChanged();
            return Result.fail(Result.WRONG_PIN, "PIN không đúng. Còn " + c.pinTriesLeft + " lần thử.", c.pinTriesLeft);
        }
        c.pinTriesLeft = LibraryRules.MAX_PIN_TRIES;
        return null;
    }

    /** Xác thực PIN → cấp mã phiên dùng một lần cho giao dịch ghi kế tiếp. */
    public Result<String> verifyPin(String cardId, String pin) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        Result<String> bad = checkPin(c, pin);
        if (bad != null) return bad;
        String token = UUID.randomUUID().toString();
        pinSessions.put(cardId, new String[]{token, String.valueOf(now() + TOKEN_TTL)});
        db.notifyChanged();
        return Result.ok(token);
    }

    private boolean consumeToken(String cardId, String token) {
        String[] s = pinSessions.remove(cardId);
        return s != null && s[0].equals(token) && Long.parseLong(s[1]) >= now();
    }

    private Result<Void> checkPuk(SmartCard c, String puk) {
        if (!LibraryRules.isValidPuk(puk)) return Result.fail(Result.INVALID, "PUK gồm đúng 8 chữ số.");
        if (!Hashing.matches(c.id, puk, c.pukHash)) {
            c.pukTriesLeft = Math.max(0, c.pukTriesLeft - 1);
            if (c.pukTriesLeft == 0) {
                c.status = CardStatus.CANCELLED;
                LibraryTransaction t = newTx(TxType.UNBLOCK, c);
                t.status = TxStatus.FAILED; t.detail = "Nhập sai PUK 5 lần — thẻ bị hủy";
                t.balanceAfter = c.balance; t.debtAfter = c.debt; t.counterAfter = c.counter;
                db.journal.add(0, t);
                db.notifyChanged();
                return Result.fail(Result.CARD_CANCELLED, "Nhập sai PUK 5 lần. Thẻ " + c.cardNo + " bị vô hiệu hóa vĩnh viễn.", 0);
            }
            db.notifyChanged();
            return Result.fail(Result.WRONG_PUK, "PUK không đúng. Còn " + c.pukTriesLeft + " lần thử.", c.pukTriesLeft);
        }
        return null;
    }

    // ============================== Writes ==============================

    private LibraryTransaction newTx(TxType type, SmartCard c) {
        LibraryTransaction t = new LibraryTransaction();
        t.id = db.nextTxId(); t.type = type; t.cardId = c.id; t.cardNo = c.cardNo; t.readerId = c.readerId;
        t.readerName = c.holderName; t.time = now();
        t.balanceBefore = c.balance; t.debtBefore = c.debt; t.counterBefore = c.counter;
        UserAccount u = SessionManager.get().user();
        t.operator = u == null ? "Hệ thống" : u.displayName;
        return t;
    }

    /**
     * Ghi giao dịch lên chip + nhật ký. Khi bật "mô phỏng mất phản hồi", chip vẫn ghi
     * nhưng Backend không nhận được kết quả → giao dịch chuyển sang chờ đối soát.
     */
    private Result<LibraryTransaction> commit(LibraryTransaction t, SmartCard c) {
        boolean unknown = db.simulateUnknownNext && t.type.writesCard;
        if (t.type.writesCard) {
            c.counter++;
            c.history.add(0, new CardLogEntry(c.counter, t.type, t.amount, t.time, t.id));
            while (c.history.size() > LibraryRules.MAX_CARD_HISTORY) c.history.remove(c.history.size() - 1);
        }
        t.balanceAfter = c.balance; t.debtAfter = c.debt; t.counterAfter = c.counter;
        c.lastSyncAt = now();
        db.journal.add(0, t);
        if (unknown) {
            db.simulateUnknownNext = false;
            t.status = TxStatus.PENDING;
            t.note = "Không nhận được phản hồi từ CardGateway. Kết quả chưa xác định.";
            ReconIssue r = new ReconIssue();
            r.id = db.nextId("r"); r.kind = ReconIssue.Kind.UNKNOWN_RESULT; r.cardId = c.id; r.cardNo = c.cardNo;
            r.readerName = c.holderName; r.txId = t.id; r.txType = t.type; r.journalCounter = c.journalCounter + 1;
            r.journalBalance = t.balanceAfter; r.detectedAt = now();
            r.timeline.add("Gửi lệnh " + t.type.label.toLowerCase(Locale.ROOT) + " tới CardGateway");
            r.timeline.add("Hết thời gian chờ phản hồi — đánh dấu chờ đối soát");
            db.issues.put(r.id, r);
            db.notifyChanged();
            return Result.failWith(t.copy(), Result.UNKNOWN_RESULT,
                    "Không nhận được phản hồi từ thẻ. Giao dịch " + t.id + " đã được đánh dấu chờ đối soát.");
        }
        if (t.type.writesCard) c.journalCounter++;
        t.status = TxStatus.SUCCESS;
        db.notifyChanged();
        return Result.ok(t.copy());
    }

    private Result<LibraryTransaction> requireToken(SmartCard c, String token) {
        Result<Void> u = cardUsable(c);
        if (!u.isOk()) return Result.fail(u.code, u.message);
        if (!consumeToken(c.id, token)) return Result.fail(Result.AUTH_REQUIRED, "Phiên xác thực PIN đã hết hạn. Vui lòng nhập lại PIN.");
        return null;
    }

    public Result<LibraryTransaction> issueCard(String cardId, String readerId, String pin, String puk, int years, String photoUri) {
        SmartCard c = db.cards.get(cardId);
        Reader r = db.readers.get(readerId);
        if (c == null || r == null) return Result.fail(Result.NOT_FOUND, "Thiếu thẻ hoặc bạn đọc.");
        if (c.status != CardStatus.UNISSUED) return Result.fail(Result.CARD_STATE, "Thẻ " + c.cardNo + " đã được phát hành, không thể phát hành lại.");
        if (r.cardId != null) return Result.fail(Result.CARD_STATE, r.fullName + " đã có thẻ thư viện.");
        if (!LibraryRules.isValidPin(pin)) return Result.fail(Result.INVALID, "PIN gồm 4–6 chữ số.");
        if (!LibraryRules.isValidPuk(puk)) return Result.fail(Result.INVALID, "PUK gồm đúng 8 chữ số.");
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.YEAR, years);
        c.readerId = r.id; c.holderName = r.fullName; c.studentCode = r.studentCode; c.faculty = r.faculty; c.cohort = r.cohort;
        c.status = CardStatus.ACTIVE; c.issuedAt = now(); c.expiresAt = cal.getTimeInMillis();
        c.balance = 0; c.debt = 0; c.counter = 0; c.journalCounter = 0; c.history.clear(); c.borrowedCopies.clear();
        c.pinHash = Hashing.hash(c.id, pin); c.pukHash = Hashing.hash(c.id, puk);
        c.pinTriesLeft = LibraryRules.MAX_PIN_TRIES; c.pukTriesLeft = LibraryRules.MAX_PUK_TRIES; c.pukUsed = false;
        c.photoUri = photoUri;
        r.cardId = c.id;
        LibraryTransaction t = newTx(TxType.ISSUE, c);
        t.detail = "Phát hành cho " + r.fullName + " · hạn " + Fmt.date(c.expiresAt);
        return commit(t, c);
    }

    public Result<LibraryTransaction> changePin(String cardId, String oldPin, String newPin) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (!LibraryRules.isValidPin(newPin)) return Result.fail(Result.INVALID, "PIN mới gồm 4–6 chữ số.");
        Result<String> bad = checkPin(c, oldPin);
        if (bad != null) return Result.fail(bad.code, bad.message, bad.triesLeft);
        if (oldPin.equals(newPin)) return Result.fail(Result.INVALID, "PIN mới phải khác PIN hiện tại.");
        c.pinHash = Hashing.hash(c.id, newPin);
        LibraryTransaction t = newTx(TxType.CHANGE_PIN, c);
        t.detail = "Đổi PIN tại quầy";
        return commit(t, c);
    }

    /** Bước 1 của mở khóa: chỉ kiểm tra PUK (đếm số lần sai). */
    public Result<Boolean> verifyPuk(String cardId, String puk) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (c.status == CardStatus.CANCELLED) return Result.fail(Result.CARD_CANCELLED, "Thẻ đã bị hủy.");
        Result<Void> bad = checkPuk(c, puk);
        if (bad != null) return Result.fail(bad.code, bad.message, bad.triesLeft);
        return Result.ok(true);
    }

    public Result<LibraryTransaction> unblockPin(String cardId, String puk, String newPin) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (c.status != CardStatus.PIN_BLOCKED) return Result.fail(Result.CARD_STATE, "Thẻ không ở trạng thái khóa PIN.");
        if (!LibraryRules.isValidPin(newPin)) return Result.fail(Result.INVALID, "PIN mới gồm 4–6 chữ số.");
        Result<Void> bad = checkPuk(c, puk);
        if (bad != null) return Result.fail(bad.code, bad.message, bad.triesLeft);
        c.pinHash = Hashing.hash(c.id, newPin);
        c.pinTriesLeft = LibraryRules.MAX_PIN_TRIES; c.pukTriesLeft = LibraryRules.MAX_PUK_TRIES; c.pukUsed = true;
        c.status = c.expiresAt < now() ? CardStatus.EXPIRED : CardStatus.ACTIVE;
        LibraryTransaction t = newTx(TxType.UNBLOCK, c);
        t.detail = "Mở khóa bằng PUK · đặt PIN mới";
        return commit(t, c);
    }

    /** Gia hạn thẻ: thủ thư nhập PUK (không cần PIN của chủ thẻ). */
    public Result<LibraryTransaction> renewCard(String cardId, String puk, long newExpiry) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (c.status != CardStatus.ACTIVE && c.status != CardStatus.EXPIRED) {
            return Result.fail(Result.CARD_STATE, "Thẻ ở trạng thái \"" + c.status.label + "\" không thể gia hạn.");
        }
        if (newExpiry <= c.expiresAt) return Result.fail(Result.INVALID, "Hạn mới phải sau hạn hiện tại (" + Fmt.date(c.expiresAt) + ").");
        Result<Void> bad = checkPuk(c, puk);
        if (bad != null) return Result.fail(bad.code, bad.message, bad.triesLeft);
        long old = c.expiresAt;
        c.expiresAt = newExpiry;
        c.pukTriesLeft = LibraryRules.MAX_PUK_TRIES;
        if (c.status == CardStatus.EXPIRED && newExpiry > now()) c.status = CardStatus.ACTIVE;
        LibraryTransaction t = newTx(TxType.RENEW, c);
        t.detail = "Gia hạn " + Fmt.date(old) + " → " + Fmt.date(c.expiresAt) + " · xác thực PUK";
        t.dueAt = c.expiresAt;
        return commit(t, c);
    }

    public Result<LibraryTransaction> revokeCard(String cardId, String reason) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (reason == null || reason.trim().isEmpty()) return Result.fail(Result.INVALID, "Chọn lý do thu hồi.");
        if (c.status == CardStatus.UNISSUED || c.status == CardStatus.REVOKED || c.status == CardStatus.CANCELLED) {
            return Result.fail(Result.CARD_STATE, "Thẻ ở trạng thái \"" + c.status.label + "\" không thể thu hồi.");
        }
        c.status = CardStatus.REVOKED; c.revokeReason = reason;
        LibraryTransaction t = newTx(TxType.REVOKE, c);
        t.detail = "Thu hồi · lý do: " + reason;
        return commit(t, c);
    }

    public Result<LibraryTransaction> updateProfile(String cardId, String token, String name, String faculty, String cohort) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (name == null || name.trim().length() < 2) return Result.fail(Result.INVALID, "Họ tên không hợp lệ.");
        Result<LibraryTransaction> bad = requireToken(c, token);
        if (bad != null) return bad;
        c.holderName = name.trim(); c.faculty = faculty; c.cohort = cohort;
        Reader r = db.readers.get(c.readerId);
        if (r != null) { r.fullName = c.holderName; r.faculty = faculty; r.cohort = cohort; }
        LibraryTransaction t = newTx(TxType.PROFILE, c);
        t.detail = "Ghi hồ sơ mới lên thẻ";
        return commit(t, c);
    }

    public Result<LibraryTransaction> updatePhoto(String cardId, String token, String photoUri, int jpegBytes) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        if (jpegBytes <= 0 || jpegBytes > LibraryRules.MAX_CARD_PHOTO_BYTES) {
            return Result.fail(Result.INVALID, "Ảnh phải ≤ " + Fmt.bytes(LibraryRules.MAX_CARD_PHOTO_BYTES) + " sau khi nén.");
        }
        Result<LibraryTransaction> bad = requireToken(c, token);
        if (bad != null) return bad;
        c.photoUri = photoUri;
        LibraryTransaction t = newTx(TxType.PHOTO, c);
        t.detail = "Ảnh JPEG " + Fmt.bytes(jpegBytes) + " (mô phỏng ghi lên chip)";
        return commit(t, c);
    }

    public Result<LibraryTransaction> borrow(String cardId, String copyId, String token) {
        SmartCard c = db.cards.get(cardId);
        BookCopy cp = db.copies.get(copyId);
        if (c == null || cp == null) return Result.fail(Result.NOT_FOUND, "Thiếu thẻ hoặc bản sao.");
        refreshExpiry(c);
        if (cp.status != CopyStatus.AVAILABLE) return Result.fail(Result.NOT_ELIGIBLE, "Bản sao " + copyId + " không sẵn sàng (" + cp.status.label + ").");
        Eligibility e = LibraryRules.checkBorrow(c, activeLoansOfCard(cardId), now());
        if (!e.eligible()) return Result.fail(Result.NOT_ELIGIBLE, "Không đủ điều kiện mượn — " + e.firstFailure());
        Result<LibraryTransaction> bad = requireToken(c, token);
        if (bad != null) return bad;
        Book b = db.books.get(cp.bookId);
        Loan l = new Loan();
        l.id = db.nextId("L"); l.copyId = cp.id; l.bookId = b.id; l.readerId = c.readerId; l.cardId = c.id;
        l.readerName = c.holderName; l.bookTitle = b.title; l.bookAuthor = b.author; l.coverBg = b.coverBg; l.coverFg = b.coverFg;
        l.borrowedAt = now(); l.dueAt = l.borrowedAt + LibraryRules.LOAN_DAYS * LibraryRules.DAY;
        db.loans.put(l.id, l);
        cp.status = CopyStatus.BORROWED; cp.loanId = l.id;
        c.borrowedCopies.add(cp.id);
        LibraryTransaction t = newTx(TxType.BORROW, c);
        t.bookTitle = b.title; t.copyId = cp.id; t.loanId = l.id; t.dueAt = l.dueAt;
        t.detail = cp.id + " · " + b.title;
        l.borrowTxId = t.id;
        return commit(t, c);
    }

    public Result<LibraryTransaction> returnBook(String cardId, String loanId, String token) {
        SmartCard c = db.cards.get(cardId);
        Loan l = db.loans.get(loanId);
        if (c == null || l == null) return Result.fail(Result.NOT_FOUND, "Thiếu thẻ hoặc lượt mượn.");
        if (!l.isActive() || !cardId.equals(l.cardId)) return Result.fail(Result.INVALID, "Lượt mượn không thuộc thẻ này hoặc đã trả.");
        Result<LibraryTransaction> bad = requireToken(c, token);
        if (bad != null) return bad;
        ReturnQuote q = quote(l, c, now());
        // Tạo bản ghi trước khi quyết toán để lưu đúng số dư/nợ trước giao dịch
        LibraryTransaction t = newTx(TxType.RETURN, c);
        l.returnedAt = q.returnAt; l.fine = q.fine; l.finePaidFromBalance = q.fromBalance; l.fineToDebt = q.toDebt;
        c.balance -= q.fromBalance; c.debt += q.toDebt;
        BookCopy cp = db.copies.get(l.copyId);
        if (cp != null) { cp.status = CopyStatus.AVAILABLE; cp.loanId = null; }
        c.borrowedCopies.remove(l.copyId);
        t.bookTitle = l.bookTitle; t.copyId = l.copyId; t.loanId = l.id; t.dueAt = l.dueAt;
        t.fine = q.fine; t.finePaidFromBalance = q.fromBalance; t.fineToDebt = q.toDebt; t.amount = q.fine;
        t.detail = l.copyId + " · " + l.bookTitle + (q.overdueDays > 0 ? " · trễ " + q.overdueDays + " ngày" : " · đúng hạn");
        l.returnTxId = t.id;
        return commit(t, c);
    }

    public Result<LibraryTransaction> topUp(String cardId, long amount, String token) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        String err = LibraryRules.validateTopUp(c.balance, amount);
        if (err != null) return Result.fail(Result.INVALID, err);
        Result<LibraryTransaction> bad = requireToken(c, token);
        if (bad != null) return bad;
        c.balance += amount; // Nạp tiền KHÔNG tự trừ nợ
        LibraryTransaction t = newTx(TxType.TOP_UP, c);
        t.balanceBefore = c.balance - amount; t.amount = amount; t.detail = "Nạp tại quầy";
        return commit(t, c);
    }

    public Result<LibraryTransaction> payFine(String cardId, long amount, String token) {
        SmartCard c = db.cards.get(cardId);
        if (c == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy thẻ.");
        String err = LibraryRules.validateFinePayment(c.balance, c.debt, amount);
        if (err != null) return Result.fail(Result.INVALID, err);
        Result<LibraryTransaction> bad = requireToken(c, token);
        if (bad != null) return bad;
        LibraryTransaction t = newTx(TxType.PAY_FINE, c);
        c.balance -= amount; c.debt -= amount;
        t.amount = amount; t.detail = "Thanh toán nợ phạt từ số dư";
        return commit(t, c);
    }

    // ============================== Reconciliation ==============================

    /**
     * "Kiểm tra lại": Backend đọc lại thẻ và so sánh. Không bao giờ tự sửa bộ đếm/số dư cho khớp;
     * chỉ xác nhận kết quả khi có bằng chứng trong lịch sử trên chip.
     */
    public Result<ReconIssue> recheck(String issueId) {
        ReconIssue r = db.issues.get(issueId);
        if (r == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy bản ghi đối soát.");
        SmartCard c = db.cards.get(r.cardId);
        r.checks++; r.lastCheckedAt = now();
        r.cardCounter = c.counter;
        if (r.kind == ReconIssue.Kind.COUNTER_MISMATCH) {
            r.journalCounter = c.journalCounter;
            if (c.counter == c.journalCounter) {
                r.status = ReconIssue.Status.CONFIRMED;
                r.resolution = "Bộ đếm trên thẻ và nhật ký đã khớp.";
            } else {
                r.status = ReconIssue.Status.STILL_MISMATCH;
                r.resolution = "Vẫn chênh lệch: thẻ " + Fmt.counter(c.counter) + " · nhật ký " + Fmt.counter(c.journalCounter)
                        + ". Hệ thống không tự điều chỉnh — cần thủ thư xác minh.";
            }
            r.timeline.add(Fmt.time(now()) + " · Kiểm tra lại lần " + r.checks + ": " + r.status.label);
        } else {
            LibraryTransaction tx = null;
            for (LibraryTransaction t : db.journal) if (t.id.equals(r.txId)) tx = t;
            boolean onCard = false;
            for (CardLogEntry e : c.history) if (r.txId.equals(e.txId)) onCard = true;
            if (onCard) {
                r.status = ReconIssue.Status.CONFIRMED;
                r.resolution = "Lịch sử trên thẻ có bản ghi " + r.txId + " → giao dịch đã được ghi lên thẻ. Xác nhận THÀNH CÔNG.";
                if (tx != null) { tx.status = TxStatus.SUCCESS; tx.note = "Đã xác minh qua đối soát."; }
                c.journalCounter++;
            } else {
                r.status = ReconIssue.Status.CONFIRMED;
                r.resolution = "Không tìm thấy " + r.txId + " trong lịch sử trên thẻ → giao dịch chưa được ghi. Đánh dấu THẤT BẠI, không trừ tiền.";
                if (tx != null) { tx.status = TxStatus.FAILED; tx.note = "Đối soát: thẻ không ghi nhận giao dịch."; }
            }
            r.cardBalance = c.balance;
            r.timeline.add(Fmt.time(now()) + " · Đọc lại thẻ: " + (onCard ? "có bản ghi" : "không có bản ghi"));
        }
        db.notifyChanged();
        return Result.ok(r.copy());
    }

    public Result<ReconIssue> escalate(String issueId) {
        ReconIssue r = db.issues.get(issueId);
        if (r == null) return Result.fail(Result.NOT_FOUND, "Không tìm thấy bản ghi đối soát.");
        r.status = ReconIssue.Status.INVESTIGATING;
        r.resolution = "Đã chuyển bộ phận điều tra. Thẻ cần được xác minh trước khi tiếp tục giao dịch ghi.";
        r.timeline.add(Fmt.time(now()) + " · Chuyển điều tra");
        db.notifyChanged();
        return Result.ok(r.copy());
    }
}
