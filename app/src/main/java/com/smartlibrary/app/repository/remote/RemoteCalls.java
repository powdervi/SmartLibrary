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
        return Result.httpFail(status, code, message, fields);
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
