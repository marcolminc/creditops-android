# CreditOps Retrofit Java Template

## 1. Required Gradle dependencies

```gradle
implementation 'com.squareup.retrofit2:retrofit:2.11.0'
implementation 'com.squareup.retrofit2:converter-gson:2.11.0'
implementation 'com.squareup.okhttp3:okhttp:4.12.0'
implementation 'com.squareup.okhttp3:logging-interceptor:4.12.0'
```

## 2. ApiClient.java

```java
package com.creditops.data.remote;

import android.content.Context;

import com.creditops.session.SessionManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {
    private static final String BASE_URL = "https://creditops-api.duckdns.org/api/v1/";
    private static Retrofit retrofit;

    private ApiClient() {}

    public static synchronized CreditOpsApi getApi(Context context) {
        if (retrofit == null) {
            SessionManager sessionManager = new SessionManager(context.getApplicationContext());

            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new AuthInterceptor(sessionManager))
                    .authenticator(new TokenAuthenticator(sessionManager))
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .build();

            retrofit = new Retrofit.Builder()
                    .baseUrl(BASE_URL)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }

        return retrofit.create(CreditOpsApi.class);
    }
}
```

## 3. AuthInterceptor.java

```java
package com.creditops.data.remote;

import com.creditops.session.SessionManager;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

public class AuthInterceptor implements Interceptor {
    private final SessionManager sessionManager;

    public AuthInterceptor(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();

        Request.Builder builder = original.newBuilder()
                .header("Accept", "application/json")
                .header("Content-Type", "application/json");

        String token = sessionManager.getAccessToken();
        if (token != null && !token.isEmpty()) {
            builder.header("Authorization", "Bearer " + token);
        }

        return chain.proceed(builder.build());
    }
}
```

## 4. CreditOpsApi.java

```java
package com.creditops.data.remote;

import com.creditops.data.model.ApiResponse;
import com.creditops.data.model.auth.ChangePinRequest;
import com.creditops.data.model.auth.LoginRequest;
import com.creditops.data.model.auth.LoginResponse;
import com.creditops.data.model.auth.RefreshRequest;
import com.creditops.data.model.devices.DeviceRegisterRequest;
import com.creditops.data.model.devices.DisableDeviceRequest;
import com.creditops.data.model.field.ReviewFieldRecordRequest;
import com.creditops.data.model.users.CreateUserRequest;
import com.creditops.data.model.users.ForceLogoutRequest;
import com.creditops.data.model.users.ResetPinRequest;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface CreditOpsApi {
    @POST("auth/login")
    Call<LoginResponse> login(@Body LoginRequest request);

    @POST("auth/refresh")
    Call<LoginResponse> refresh(@Body RefreshRequest request);

    @GET("auth/me")
    Call<ApiResponse<Object>> me();

    @POST("auth/logout")
    Call<ApiResponse<Object>> logout();

    @POST("auth/change-pin")
    Call<ApiResponse<Object>> changePin(@Body ChangePinRequest request);

    @GET("users")
    Call<ApiResponse<Object>> users(
            @Query("role") String role,
            @Query("status") String status,
            @Query("search") String search,
            @Query("page") Integer page,
            @Query("per_page") Integer perPage
    );

    @POST("users")
    Call<ApiResponse<Object>> createUser(@Body CreateUserRequest request);

    @POST("users/{user}/reset-pin")
    Call<ApiResponse<Object>> resetPin(@Path("user") long userId, @Body ResetPinRequest request);

    @POST("users/{user}/force-logout")
    Call<ApiResponse<Object>> forceLogout(@Path("user") long userId, @Body ForceLogoutRequest request);

    @GET("devices")
    Call<ApiResponse<Object>> devices(
            @Query("status") String status,
            @Query("user_id") Long userId,
            @Query("page") Integer page,
            @Query("per_page") Integer perPage
    );

    @POST("devices/register")
    Call<ApiResponse<Object>> registerDevice(@Body DeviceRegisterRequest request);

    @POST("devices/{userDevice}/disable")
    Call<ApiResponse<Object>> disableDevice(@Path("userDevice") long userDeviceId, @Body DisableDeviceRequest request);

    @GET("reports/summary")
    Call<ApiResponse<Object>> summaryReport();

    @GET("reports/collections")
    Call<ApiResponse<Object>> collectionsReport(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("reports/loans")
    Call<ApiResponse<Object>> loansReport(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("reports/officers")
    Call<ApiResponse<Object>> officersReport(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("repayments/{repayment}/receipt")
    Call<ApiResponse<Object>> repaymentReceipt(@Path("repayment") long repaymentId);

    @POST("field-visits/{fieldVisit}/review")
    Call<ApiResponse<Object>> reviewFieldVisit(@Path("fieldVisit") long fieldVisitId, @Body ReviewFieldRecordRequest request);

    @POST("field-evidences/{fieldEvidence}/review")
    Call<ApiResponse<Object>> reviewFieldEvidence(@Path("fieldEvidence") long fieldEvidenceId, @Body ReviewFieldRecordRequest request);

    @GET("system/support/overview")
    Call<ApiResponse<Object>> supportOverview();

    @GET("system/support/users")
    Call<ApiResponse<Object>> supportUsers(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("system/support/devices")
    Call<ApiResponse<Object>> supportDevices(@Query("page") Integer page, @Query("per_page") Integer perPage);

    @GET("system/support/audit-events")
    Call<ApiResponse<Object>> supportAuditEvents(@Query("page") Integer page, @Query("per_page") Integer perPage);
}
```

## 5. TokenAuthenticator.java responsibility

```text
When backend returns 401:
1. Read refresh_token from SessionManager.
2. Call POST /auth/refresh.
3. Save new access_token and refresh_token.
4. Retry original request once.
5. If refresh fails, clear session and send user to login.
```
