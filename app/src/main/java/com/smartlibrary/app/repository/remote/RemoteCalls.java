package com.smartlibrary.app.repository.remote;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiEnvelope;
import com.smartlibrary.app.repository.RepoCallback;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Chuyển phản hồi Retrofit theo envelope Backend ({@code data/page/error}) thành {@link Result}.
 * Luôn đọc error body (code, message, requestId, fieldErrors) thay vì chỉ dựa vào HTTP status.
 * Không bao giờ thay lỗi Backend bằng dữ liệu demo.
 */
public final class RemoteCalls {
    public interface Mapper<A, B> { B map(A in); }

    private static final Gson GSON = new Gson();

    /** Gọi khi Backend từ chối credentials của phiên đang đăng nhập (401 ngoài lời gọi đăng nhập). */
    private final Runnable onSessionRejected;

    public RemoteCalls(@Nullable Runnable onSessionRejected) {
        this.onSessionRejected = onSessionRejected;
    }

    /** Nhận toàn bộ envelope (cần khi đọc {@code page}). */
    public <T, R> void enqueue(Call<ApiEnvelope<T>> call, Mapper<ApiEnvelope<T>, R> mapper, RepoCallback<R> cb) {
        call.enqueue(new Callback<ApiEnvelope<T>>() {
            @Override
            public void onResponse(Call<ApiEnvelope<T>> c, Response<ApiEnvelope<T>> response) {
                cb.onResult(toResult(response, mapper, true));
            }

            @Override
            public void onFailure(Call<ApiEnvelope<T>> c, Throwable t) {
                cb.onResult(networkFailure(t));
            }
        });
    }

    /** Chỉ cần {@code data}. */
    public <T, R> void enqueueData(Call<ApiEnvelope<T>> call, Mapper<T, R> mapper, RepoCallback<R> cb) {
        enqueue(call, env -> mapper.map(env.data), cb);
    }

    /** Endpoint trả 204 không body (DELETE). sessionCall=false: 401 không làm hết phiên đăng nhập. */
    public void enqueueNoContent(Call<Void> call, boolean sessionCall, RepoCallback<Void> cb) {
        call.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> c, Response<Void> response) {
                cb.onResult(toNoContentResult(response, sessionCall));
            }

            @Override
            public void onFailure(Call<Void> c, Throwable t) {
                cb.onResult(networkFailure(t));
            }
        });
    }

    /** Phản hồi nhị phân (vd GET_PHOTO {@code image/jpeg}) hoặc JSON envelope; lỗi vẫn đọc envelope {@code error}. */
    public interface BytesMapper<R> { R map(@Nullable String contentType, @Nullable String sha256Hex, byte[] body); }

    public <R> void enqueueBytes(Call<ResponseBody> call, BytesMapper<R> mapper, RepoCallback<R> cb) {
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> c, Response<ResponseBody> response) {
                cb.onResult(toBytesResult(response, mapper));
            }

            @Override
            public void onFailure(Call<ResponseBody> c, Throwable t) {
                cb.onResult(networkFailure(t));
            }
        });
    }

    <R> Result<R> toBytesResult(Response<ResponseBody> response, BytesMapper<R> mapper) {
        if (!response.isSuccessful()) {
            Result<R> fail = parseError(response.code(), response.errorBody());
            if (response.code() == 401 && onSessionRejected != null) onSessionRejected.run();
            return fail;
        }
        ResponseBody body = response.body();
        if (body == null) return Result.fail(Result.BAD_RESPONSE, "Máy chủ trả dữ liệu không đúng định dạng.");
        try {
            String type = body.contentType() == null ? null : body.contentType().toString();
            R out = mapper.map(type, response.headers().get("X-Photo-Sha256"), body.bytes());
            if (out == null) return Result.fail(Result.BAD_RESPONSE, "Máy chủ trả dữ liệu không đúng định dạng.");
            return Result.ok(out);
        } catch (IOException e) {
            return Result.fail(Result.NETWORK, "Mất kết nối khi đang nhận dữ liệu. Thử đọc lại.");
        } catch (RuntimeException e) {
            return Result.fail(Result.BAD_RESPONSE, "Máy chủ trả dữ liệu không đúng định dạng.");
        } finally {
            body.close();
        }
    }

    Result<Void> toNoContentResult(Response<Void> response, boolean sessionCall) {
        if (response.isSuccessful()) return Result.ok(null);
        Result<Void> fail = parseError(response.code(), response.errorBody());
        if (sessionCall && response.code() == 401 && onSessionRejected != null) onSessionRejected.run();
        return fail;
    }

    <T, R> Result<R> toResult(Response<ApiEnvelope<T>> response, Mapper<ApiEnvelope<T>, R> mapper, boolean sessionCall) {
        if (!response.isSuccessful()) {
            Result<R> fail = parseError(response.code(), response.errorBody());
            if (sessionCall && response.code() == 401 && onSessionRejected != null) onSessionRejected.run();
            return fail;
        }
        ApiEnvelope<T> body = response.body();
        if (body == null || body.data == null) {
            return Result.fail(Result.BAD_RESPONSE, "Máy chủ trả dữ liệu không đúng định dạng.");
        }
        try {
            return Result.ok(mapper.map(body));
        } catch (RuntimeException e) {
            return Result.fail(Result.BAD_RESPONSE, "Máy chủ trả dữ liệu không đúng định dạng.");
        }
    }

    static <R> Result<R> networkFailure(Throwable t) {
        if (t instanceof IOException) {
            return Result.fail(Result.NETWORK, "Không kết nối được máy chủ. Kiểm tra mạng và Backend rồi thử lại.");
        }
        return Result.fail(Result.BAD_RESPONSE, "Máy chủ trả dữ liệu không đúng định dạng.");
    }

    static <R> Result<R> parseError(int status, @Nullable ResponseBody errorBody) {
        ApiEnvelope.ApiError err = null;
        if (errorBody != null) {
            try {
                ApiEnvelope<?> env = GSON.fromJson(errorBody.charStream(), ApiEnvelope.class);
                if (env != null) err = env.error;
            } catch (JsonParseException | IllegalStateException e) {
                err = null;
            } finally {
                errorBody.close();
            }
        }
        String code = err != null && err.code != null ? err.code : "HTTP_" + status;
        Map<String, String> fields = new LinkedHashMap<>();
        if (err != null && err.fieldErrors != null) {
            for (ApiEnvelope.FieldViolation v : err.fieldErrors) {
                if (v != null && v.field != null && !fields.containsKey(v.field)) fields.put(v.field, fieldMessage(v.message));
            }
        }
        String message = message(status, code, err == null ? null : err.message, err == null ? null : err.requestId);
        Map<String, Object> details = err == null ? null : err.details;
        return Result.httpFail(status, code, message, fields, intDetail(details, "pinTriesLeft"), details);
    }

    /** Đọc số nguyên trong error.details (Gson đọc số JSON thành Double); -1 nếu thiếu/sai kiểu. */
    static int intDetail(@Nullable Map<String, Object> details, String key) {
        if (details == null) return -1;
        Object v = details.get(key);
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (d >= 0 && d <= Integer.MAX_VALUE && d == Math.floor(d)) return (int) d;
        }
        return -1;
    }

    /** Số nguyên dài trong error.details (operationId, cardId); -1 nếu thiếu/sai kiểu. */
    public static long longDetail(@Nullable Map<String, Object> details, String key) {
        if (details == null) return -1;
        Object v = details.get(key);
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (d >= 0 && d <= 9.007199254740992E15 && d == Math.floor(d)) return (long) d;
        }
        return -1;
    }

    /** Chuỗi trong error.details (observedState, sw); null nếu thiếu. */
    @Nullable
    public static String stringDetail(@Nullable Map<String, Object> details, String key) {
        Object v = details == null ? null : details.get(key);
        return v instanceof String ? (String) v : null;
    }

    /** Thông điệp tiếng Việt theo error.code; không có thì theo nhóm HTTP status. */
    static String message(int status, String code, @Nullable String serverMessage, @Nullable String requestId) {
        switch (code) {
            case "INVALID_CREDENTIALS": return "Tên đăng nhập hoặc mật khẩu không đúng.";
            case "ACCOUNT_LOCKED": return "Tài khoản đã bị khóa. Liên hệ quản trị viên.";
            case "ACCOUNT_DISABLED": return "Tài khoản đã bị vô hiệu hóa. Liên hệ quản trị viên.";
            case "AUTHENTICATION_REQUIRED": return "Phiên đăng nhập không còn hợp lệ. Vui lòng đăng nhập lại.";
            case "ACCESS_DENIED": return "Bạn không có quyền thực hiện chức năng này.";
            case "VALIDATION_FAILED": return "Dữ liệu không hợp lệ. Kiểm tra các trường được đánh dấu.";
            case "MALFORMED_REQUEST": return "Yêu cầu gửi lên không hợp lệ.";
            case "INVALID_SORT": return "Tham số sắp xếp không được Backend hỗ trợ.";
            case "STUDENT_NOT_FOUND": return "Không tìm thấy sinh viên.";
            case "STUDENT_PROFILE_NOT_FOUND": return "Tài khoản chưa được liên kết với hồ sơ sinh viên.";
            case "STUDENT_CODE_ALREADY_EXISTS": return "MSSV đã tồn tại.";
            case "DATA_CONFLICT": return "Dữ liệu xung đột với bản ghi hiện có. Tải lại rồi thử lại.";
            case "RESOURCE_NOT_FOUND": return "Không tìm thấy tài nguyên yêu cầu.";
            // Card Session (CardGateway) — REST_API_CONTRACT_CURRENT §5
            case "CARD_READER_BUSY": return "Đầu đọc đang bận (đang có phiên khác). Thử lại sau giây lát.";
            case "CARD_NOT_PRESENT": return "Không có thẻ trong đầu đọc. Đặt thẻ vào đầu đọc ảo rồi thử lại.";
            case "CARD_SESSION_NOT_FOUND": return "Phiên làm việc với thẻ đã hết hạn hoặc đã đóng. Cắm lại thẻ để mở phiên mới.";
            case "CARD_READER_NOT_FOUND": return "Không tìm thấy đầu đọc đã cấu hình trên Backend.";
            case "CARD_READER_UNAVAILABLE": return "Đầu đọc không khả dụng (CardGateway/PC-SC chưa sẵn sàng).";
            case "CARD_MISMATCH": return "Thẻ trong đầu đọc đã thay đổi. Phiên đã đóng — cắm lại thẻ.";
            case "CARD_NOT_FOUND": return "Không tìm thấy thẻ.";
            case "CARD_TIMEOUT": return "Thẻ không phản hồi kịp thời. Phiên đã bị huỷ — cắm lại thẻ.";
            case "CARD_COMMUNICATION_FAILED": return "Mất liên lạc với thẻ. Phiên đã bị huỷ — cắm lại thẻ.";
            case "CARD_APPLET_NOT_FOUND": return "Thẻ chưa cài applet Thư viện.";
            case "CARD_COMMAND_REJECTED": return "Thẻ từ chối lệnh" + (serverMessage == null ? "." : " (" + serverMessage + ").");
            case "CARD_RESPONSE_INVALID": return "Thẻ trả dữ liệu không đúng định dạng.";
            // M2 draft §0.2 — VERIFY_PIN / GET_INFO
            case "CARD_NOT_ISSUED": return "Thẻ chưa được phát hành (thẻ trắng) nên chưa có PIN.";
            case "CARD_PIN_INCORRECT": return "PIN không đúng.";
            case "CARD_PIN_BLOCKED": return "PIN đã bị khoá. Cần thủ thư mở khoá bằng PUK.";
            case "CARD_DESTROYED": return "Thẻ đã bị huỷ (nhập sai PUK quá số lần). Cần phát hành thẻ mới.";
            case "CARD_PIN_NOT_VERIFIED": return "Phiên PIN trên thẻ không còn. Nhập PIN lại để đọc hồ sơ.";
            // M3-PIN-B1 — CHANGE_PIN
            case "CARD_NOT_REGISTERED": return "Thẻ trong đầu đọc chưa có trong hồ sơ thư viện (MySQL). Không đổi PIN được.";
            case "CARD_NOT_ACTIVE": return "Thẻ không ở trạng thái đã phát hành và đang hoạt động trong hồ sơ thư viện. Không đổi PIN được.";
            case "CARD_PIN_CHANGE_UNKNOWN": return "Chưa thể xác định PIN đã đổi hay chưa (mất phản hồi từ thẻ). Phiên đã đóng. Không thử lại PIN cũ hoặc mới — báo thủ thư phụ trách.";
            // M3 FINAL — mã ĐỀ XUẤT (Backend chưa công bố REST_API_CONTRACT_M3.md); mã lạ vẫn rơi về nhóm HTTP status.
            case "CARD_PUK_INCORRECT": return "PUK không đúng. PIN không đổi.";
            case "CARD_UNBLOCK_UNKNOWN": return "Chưa thể xác định thẻ đã được mở khoá hay chưa (mất phản hồi từ thẻ). Phiên đã đóng. Không thử lại PUK — báo thủ thư phụ trách.";
            case "CARD_PROFILE_UPDATE_UNKNOWN": return "Chưa thể xác định hồ sơ trên chip đã được ghi hay chưa. Phiên đã đóng. Không gửi lại — cắm lại thẻ, xác thực PIN và đọc hồ sơ để đối chiếu.";
            case "CARD_WRITE_UNKNOWN": return "Đã gửi lệnh ghi nhưng không nhận được phản hồi từ thẻ — chưa thể xác định thẻ đã đổi hay chưa. Phiên đã đóng. Không gửi lại; cắm lại thẻ, xác thực PIN và đọc thẻ để đối chiếu.";
            case "CARD_WRITE_VERIFY_FAILED": return "Thẻ báo ghi xong nhưng dữ liệu đọc lại không khớp — chưa rõ dữ liệu trên chip. Không gửi lại tự động; cắm lại thẻ, xác thực PIN và đọc thẻ để đối chiếu.";
            case "UNSUPPORTED_MEDIA_TYPE": return "Máy chủ không nhận định dạng dữ liệu đã gửi (cần image/jpeg).";
            case "NOT_ACCEPTABLE": return "Máy chủ không trả được định dạng ứng dụng yêu cầu.";
            case "CARD_PHOTO_WRITE_UNKNOWN": return "Chưa thể xác định ảnh trên chip đã ghi xong hay chưa. Phiên đã đóng. Cắm lại thẻ, xác thực PIN và đọc ảnh để kiểm tra.";
            case "CARD_PHOTO_INCOMPLETE": return "Ghi ảnh bị gián đoạn giữa chừng — ảnh trên chip chưa hoàn chỉnh. Cần ghi lại từ đầu.";
            case "CARD_PHOTO_TOO_LARGE": return "Ảnh vượt 3.072 byte cho phép trên chip.";
            case "CARD_PHOTO_INVALID": return "Ảnh không hợp lệ: phải là JPEG (FF D8 FF … FF D9), tối đa 3.072 byte.";
            case "CARD_PHOTO_NOT_FOUND": return "Chip chưa có ảnh.";
            // M2 v1.0 APPROVED §0.2 / §1.4 — ISSUE_CARD + reconcile
            case "STUDENT_ALREADY_HAS_CARD": return "Sinh viên đã có thẻ hiện hành (đang phát hành, đã phát hành hoặc chưa xác định). Không phát hành thêm.";
            case "CARD_NOT_BLANK": return "Thẻ trong đầu đọc không phải thẻ trắng (BLANK). Dùng thẻ trắng khác.";
            case "CARD_PROFILE_NOT_ENCODABLE": return "Hồ sơ sinh viên không ghi được lên thẻ. Sửa các trường được đánh dấu trong hồ sơ.";
            case "IDEMPOTENCY_KEY_REUSED": return "Mã giao dịch đã được dùng cho yêu cầu khác. Bắt đầu lần phát hành mới.";
            case "CARD_OPERATION_NOT_FOUND": return "Không tìm thấy giao dịch phát hành cần đối soát.";
            case "CARD_OPERATION_IN_PROGRESS": return "Giao dịch phát hành này đang được xử lý. Đợi rồi gửi lại đúng yêu cầu cũ.";
            case "CARD_OPERATION_FAILED": return "Giao dịch phát hành đã thất bại và chắc chắn chưa ghi lên thẻ.";
            case "CARD_OPERATION_UNKNOWN": return "Chưa xác định được thẻ đã được ghi hay chưa. Không phát hành lại — cần đối soát.";
            default: break;
        }
        String detail = serverMessage == null || serverMessage.isEmpty() ? "" : " (" + serverMessage + ")";
        if (status == 400) return "Yêu cầu không hợp lệ" + detail + ".";
        if (status == 401) return "Phiên đăng nhập không còn hợp lệ. Vui lòng đăng nhập lại.";
        if (status == 403) return "Bạn không có quyền thực hiện chức năng này.";
        if (status == 404) return "Không tìm thấy dữ liệu yêu cầu.";
        if (status == 409) return "Dữ liệu xung đột" + detail + ".";
        if (status == 422) return "Vi phạm quy tắc nghiệp vụ" + detail + ".";
        if (status >= 500) {
            return "Máy chủ gặp lỗi, thử lại sau" + (requestId == null ? "." : " (mã yêu cầu " + requestId + ").");
        }
        return "Máy chủ trả lỗi " + status + detail + ".";
    }

    /** Dịch các thông điệp Bean Validation phổ biến của Backend; còn lại giữ nguyên. */
    static String fieldMessage(@Nullable String m) {
        if (m == null) return "Không hợp lệ";
        if (m.equals("must not be blank")) return "Không được để trống";
        if (m.equals("must be a past date")) return "Phải là ngày trong quá khứ";
        if (m.equals("must be 4-12 letters or digits")) return "Gồm 4–12 chữ cái hoặc chữ số";
        if (m.equals("must be a valid URL")) return "URL không hợp lệ";
        if (m.startsWith("size must be between")) {
            String max = m.replaceAll(".*and\\s+(\\d+).*", "$1");
            return "Quá dài (tối đa " + max + " ký tự)";
        }
        return m;
    }
}
