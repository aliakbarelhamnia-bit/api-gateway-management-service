package com.enterprise.security.application.api.common.envelope;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Standard API Response Envelope
 *
 * مشکل requestId در سه لایه بود:
 *
 *  لایه ۱ — Jackson:
 *    @JsonInclude(NON_NULL) روی کل class
 *    هر فیلد null → از JSON حذف می‌شود
 *    FIX: requestId را از NON_NULL خارج کردیم با @JsonInclude(ALWAYS)
 *
 *  لایه ۲ — Builder:
 *    وقتی requestId در builder set نمی‌شود → null
 *    FIX: ensureRequestId() در همه factory method ها
 *
 *  لایه ۳ — Exception Handler:
 *    بعضی handler ها requestId را از req نمی‌خواندند
 *    FIX: resolveRequestId(req) در همه handler ها
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL) // روی بقیه فیلدها اعمال می‌شود
public class ApiResponse<T> {

    private final boolean success;
    private final String code;
    private final String message;
    private final T data;

    // ── این دو فیلد باید ALWAYS موجود باشند ───────────────────────────────
    @JsonInclude(JsonInclude.Include.ALWAYS) // حتی اگر null باشد نمایش داده شود
    private final String correlationId;

    @JsonInclude(JsonInclude.Include.ALWAYS) // حتی اگر null باشد نمایش داده شود
    private final String requestId;

    private final String timestamp;

    // فقط در خطا موجود است — در موفقیت null → حذف می‌شود
    private final ErrorDetail error;

    // ── Inner types ──────────────────────────────────────────────────────

    @Getter
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ErrorDetail {
        private final String errorCode;
        private final String errorMessage;
        private final List<FieldError> fieldErrors;
    }

    @Getter
    @Builder
    public static class FieldError {
        private final String field;
        private final String message;
        private final Object rejectedValue;
    }

    // ── Factory methods ───────────────────────────────────────────────────

    public static <T> ApiResponse<T> success(T data, String code,
                                              String message,
                                              String correlationId,
                                              String requestId) {
        return ApiResponse.<T>builder()
                .success(true)
                .code(code)
                .message(message)
                .data(data)
                .correlationId(ensureCorrelationId(correlationId))
                .requestId(ensureRequestId(requestId))
                .timestamp(Instant.now().toString())
                .build();
    }

    public static <T> ApiResponse<T> error(String code, String message,
                                            String correlationId,
                                            String requestId) {
        return ApiResponse.<T>builder()
                .success(false)
                .code(code)
                .message(message)
                .correlationId(ensureCorrelationId(correlationId))
                .requestId(ensureRequestId(requestId))
                .timestamp(Instant.now().toString())
                .build();
    }

    public static <T> ApiResponse<T> error(String code, String message,
                                            ErrorDetail detail,
                                            String correlationId,
                                            String requestId) {
        return ApiResponse.<T>builder()
                .success(false)
                .code(code)
                .message(message)
                .error(detail)
                .correlationId(ensureCorrelationId(correlationId))
                .requestId(ensureRequestId(requestId))
                .timestamp(Instant.now().toString())
                .build();
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /**
     * requestId را تضمین می‌کند — هرگز null نیست.
     * اگر از header نیامد → auto-generate با prefix "req-"
     */
    public static <T> ApiResponse<T> error(String code, String message) {
        return error(code, message, null, null);
    }

    public static <T> ApiResponse<T> success(T data, String code, String message) {
        return success(data, code, message, null, null);
    }

    public static String ensureRequestId(String fromHeader) {
        if (fromHeader != null && !fromHeader.isBlank()) return fromHeader;
        return "req-" + UUID.randomUUID().toString();
    }

    public static String ensureCorrelationId(String fromHeader) {
        if (fromHeader != null && !fromHeader.isBlank()) return fromHeader;
        return UUID.randomUUID().toString();
    }
}
