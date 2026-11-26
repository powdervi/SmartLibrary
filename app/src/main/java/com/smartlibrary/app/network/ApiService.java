package com.smartlibrary.app.network;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.network.dto.BookRequest;
import com.smartlibrary.app.network.dto.BorrowRequest;
import com.smartlibrary.app.network.dto.CopyRequest;
import com.smartlibrary.app.network.dto.LoginRequest;
import com.smartlibrary.app.network.dto.MoneyRequest;
import com.smartlibrary.app.network.dto.PinRequest;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Hợp đồng REST với Backend Spring Boot. Backend chịu trách nhiệm điều phối CardGateway/APDU. */
public interface ApiService {
    @POST("api/auth/login")
    Call<ApiEnvelope<UserAccount>> login(@Body LoginRequest body);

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
}
