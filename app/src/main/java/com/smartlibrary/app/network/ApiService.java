package com.smartlibrary.app.network;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.network.dto.AccountResponse;
import com.smartlibrary.app.network.dto.BookRequest;
import com.smartlibrary.app.network.dto.BorrowRequest;
import com.smartlibrary.app.network.dto.CardSessionResponse;
import com.smartlibrary.app.network.dto.ChipStatusResponse;
import com.smartlibrary.app.network.dto.CopyRequest;
import com.smartlibrary.app.network.dto.CreateStudentRequest;
import com.smartlibrary.app.network.dto.MoneyRequest;
import com.smartlibrary.app.network.dto.OpenCardSessionRequest;
import com.smartlibrary.app.network.dto.PinRequest;
import com.smartlibrary.app.network.dto.StudentResponse;
import com.smartlibrary.app.network.dto.UpdateStudentRequest;
import com.smartlibrary.app.network.dto.VirtualReaderResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Hợp đồng REST với Backend Spring Boot. Backend chịu trách nhiệm điều phối CardGateway/APDU. */
public interface ApiService {

    // ===== Auth — ĐÃ ĐỐI CHIẾU Backend (AuthController) =====

    /** Đăng nhập = xác thực HTTP Basic. Header truyền tường minh để chưa lưu credentials khi sai. */
    @GET("api/v1/auth/me")
    Call<ApiEnvelope<AccountResponse>> me(@Header("Authorization") String basicAuthorization);

    // ===== Students — ĐÃ ĐỐI CHIẾU Backend (StudentController) =====

    /** STUDENT: hồ sơ gắn với tài khoản đang xác thực. */
    @GET("api/v1/students/me")
    Call<ApiEnvelope<StudentResponse>> myStudentProfile();

    /** ADMIN. sort ∈ {studentCode, fullName, classDepartment, createdAt},{asc|desc}. */
    @GET("api/v1/students")
    Call<ApiEnvelope<List<StudentResponse>>> searchStudents(@Query("keyword") String keyword,
                                                             @Query("classDepartment") String classDepartment,
                                                             @Query("hasAccount") Boolean hasAccount,
                                                             @Query("page") Integer page,
                                                             @Query("size") Integer size,
                                                             @Query("sort") String sort);

    @GET("api/v1/students/{id}")
    Call<ApiEnvelope<StudentResponse>> student(@Path("id") long id);

    @POST("api/v1/students")
    Call<ApiEnvelope<StudentResponse>> createStudent(@Body CreateStudentRequest body);

    // ===== Users — ĐÃ ĐỐI CHIẾU Backend (UserController, ADMIN) =====

    /** Cấp tài khoản STUDENT: body {@link com.smartlibrary.app.network.dto.StudentAccountBody} (role cố định, one-shot). */
    @POST("api/v1/users")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.UserResponse>> createUser(@Body okhttp3.RequestBody accountBody);

    @PATCH("api/v1/students/{id}")
    Call<ApiEnvelope<StudentResponse>> updateStudent(@Path("id") long id, @Body UpdateStudentRequest body);

    // ===== Virtual readers & Card sessions (ADMIN) — ĐÃ ĐỐI CHIẾU Backend (CardSessionController) =====

    @GET("api/v1/virtual-readers")
    Call<ApiEnvelope<List<VirtualReaderResponse>>> virtualReaders();

    /** 201. Body tuỳ chọn; mở kết nối + SELECT AID + GET_STATUS trên Backend. */
    @POST("api/v1/card-sessions")
    Call<ApiEnvelope<CardSessionResponse>> openCardSession(@Body OpenCardSessionRequest body);

    @GET("api/v1/card-sessions/{sessionId}/status")
    Call<ApiEnvelope<ChipStatusResponse>> cardSessionStatus(@Path("sessionId") String sessionId);

    /**
     * 204, không body. Header Authorization truyền tường minh (lấy lúc gọi) để vẫn đóng được phiên
     * khi đăng xuất ngay sau đó; null = interceptor tự gắn credentials hiện tại.
     */
    @DELETE("api/v1/card-sessions/{sessionId}")
    Call<Void> closeCardSession(@Path("sessionId") String sessionId, @Header("Authorization") String authorization);

    // ===== M2 v1.0 APPROVED (Backend 6ca55a2, REST_API_CONTRACT_M2_APPROVED) — ADMIN, phiên của chính mình =====

    /**
     * §1: 201 lần đầu, 200 khi replay cùng key ({@code replayed=true}). Body {@link com.smartlibrary.app.network.dto.IssueBody}
     * (one-shot). KHÔNG tự gửi lại; retry chỉ do người dùng, cùng key + cùng body.
     */
    @POST("api/v1/cards/issue")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.IssueCardResponse>> issueCard(@Body okhttp3.RequestBody issueBody);

    /** §2: đối soát operation UNKNOWN bằng GET_STATUS qua {@code sessionId}; không gửi lệnh ghi. */
    @POST("api/v1/cards/operations/{operationId}/reconcile")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.IssueCardResponse>> reconcileIssue(
            @Path("operationId") long operationId, @Body com.smartlibrary.app.network.dto.ReconcileIssueRequest body);

    // VERIFY_PIN / GET_INFO — §3–4 (không đổi so với DRAFT 9c5f591)

    /** 200 chỉ khi thẻ trả 9000. Body {@link com.smartlibrary.app.network.dto.PinBody}. Không bao giờ tự gửi lại. */
    @POST("api/v1/card-sessions/{sessionId}/verify-pin")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.VerifyPinResponse>> verifyCardPin(
            @Path("sessionId") String sessionId, @Body okhttp3.RequestBody pinBody);

    /** GET_INFO; chỉ sau VERIFY_PIN thành công trên cùng phiên, nếu không 409 CARD_PIN_NOT_VERIFIED. */
    @GET("api/v1/card-sessions/{sessionId}/profile")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.CardProfileResponse>> cardProfile(@Path("sessionId") String sessionId);

    // CHANGE_PIN — M3-PIN-B1 (Backend 993c3bf): Backend tự VERIFY(cũ) + CHANGE_PIN trong một đơn vị.

    /** 200 chỉ khi CHANGE_PIN trả 9000. Body {@link com.smartlibrary.app.network.dto.ChangePinBody} (one-shot). */
    @POST("api/v1/card-sessions/{sessionId}/change-pin")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.ChangePinResponse>> changeCardPin(
            @Path("sessionId") String sessionId, @Body okhttp3.RequestBody changePinBody);

    // ===== CHƯA ĐỐI CHIẾU — Backend chưa có các endpoint dưới đây (xem docs/ANDROID_API_INVENTORY.md) =====

    @GET("api/books")
    Call<ApiEnvelope<List<Book>>> books(@Query("q") String query, @Query("category") String category);

    @GET("api/books/{id}")
    Call<ApiEnvelope<Book>> book(@Path("id") String id);

    @POST("api/books")
    Call<ApiEnvelope<Book>> createBook(@Body BookRequest body);

    @PUT("api/books/{id}")
    Call<ApiEnvelope<Book>> updateBook(@Path("id") String id, @Body BookRequest body);

    @GET("api/books/{id}/copies")
    Call<ApiEnvelope<List<BookCopy>>> copies(@Path("id") String bookId);

    @GET("api/copies/borrowable")
    Call<ApiEnvelope<List<BookCopy>>> borrowableCopies(@Query("q") String query);

    @POST("api/books/{id}/copies")
    Call<ApiEnvelope<BookCopy>> saveCopy(@Path("id") String bookId, @Body CopyRequest body);

    @GET("api/cards/{id}")
    Call<ApiEnvelope<SmartCard>> card(@Path("id") String id);

    @POST("api/cards/{id}/verify-pin")
    Call<ApiEnvelope<String>> verifyPin(@Path("id") String id, @Body PinRequest body);

    @POST("api/circulation/borrow")
    Call<ApiEnvelope<LibraryTransaction>> borrow(@Body BorrowRequest body);

    @POST("api/wallet/top-up")
    Call<ApiEnvelope<LibraryTransaction>> topUp(@Body MoneyRequest body);

    @POST("api/wallet/pay-fine")
    Call<ApiEnvelope<LibraryTransaction>> payFine(@Body MoneyRequest body);

    // ---- M3 FINAL: UNBLOCK / SET_INFO / SET_PHOTO / GET_PHOTO (endpoint theo Master Spec §5.3; DTO đề xuất) ----
    @POST("api/v1/card-sessions/{sessionId}/unblock")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.CardWriteResponse>> unblockCard(@Path("sessionId") String sessionId, @Body okhttp3.RequestBody body);

    @retrofit2.http.PATCH("api/v1/card-sessions/{sessionId}/profile")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.CardWriteResponse>> updateCardProfile(@Path("sessionId") String sessionId, @Body okhttp3.RequestBody body);

    @retrofit2.http.PUT("api/v1/card-sessions/{sessionId}/photo")
    Call<ApiEnvelope<com.smartlibrary.app.network.dto.CardWriteResponse>> writeCardPhoto(@Path("sessionId") String sessionId, @Body okhttp3.RequestBody body);

    @retrofit2.http.Headers("Accept: image/jpeg, application/json")
    @GET("api/v1/card-sessions/{sessionId}/photo")
    Call<okhttp3.ResponseBody> readCardPhoto(@Path("sessionId") String sessionId);
}
