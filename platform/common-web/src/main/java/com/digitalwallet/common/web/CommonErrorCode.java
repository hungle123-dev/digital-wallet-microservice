package com.digitalwallet.common.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Errors every service can answer with. Business error codes belong to each service. */
public enum CommonErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Invalid request", "Dữ liệu gửi lên không hợp lệ."),
    UNAUTHENTICATED(
            HttpStatus.UNAUTHORIZED,
            "Authentication required",
            "Token bị thiếu, không hợp lệ hoặc đã hết hạn."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Forbidden", "Bạn không có quyền thực hiện thao tác này."),
    RESOURCE_NOT_FOUND(
            HttpStatus.NOT_FOUND, "Resource not found", "Không tìm thấy tài nguyên được yêu cầu."),
    METHOD_NOT_ALLOWED(
            HttpStatus.METHOD_NOT_ALLOWED,
            "Method not allowed",
            "Đường dẫn này không hỗ trợ phương thức được dùng."),
    NOT_ACCEPTABLE(
            HttpStatus.NOT_ACCEPTABLE,
            "Not acceptable",
            "Không có định dạng phản hồi nào phù hợp với header Accept."),
    PAYLOAD_TOO_LARGE(
            HttpStatus.CONTENT_TOO_LARGE, "Payload too large", "Nội dung gửi lên quá lớn."),
    UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "Unsupported media type",
            "Định dạng nội dung không được hỗ trợ."),
    INTERNAL_ERROR(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "Internal error",
            "Hệ thống gặp lỗi. Vui lòng thử lại sau."),
    SERVICE_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Service unavailable",
            "Hệ thống tạm thời không phục vụ được. Vui lòng thử lại sau.");

    private final HttpStatus status;
    private final String title;
    private final String detail;

    CommonErrorCode(HttpStatus status, String title, String detail) {
        this.status = status;
        this.title = title;
        this.detail = detail;
    }

    static CommonErrorCode forStatus(HttpStatusCode status) {
        for (CommonErrorCode code : values()) {
            if (code.status.value() == status.value()) {
                return code;
            }
        }
        return status.is4xxClientError() ? VALIDATION_ERROR : INTERNAL_ERROR;
    }

    public ProblemDetail toProblem() {
        return toProblem(status);
    }

    ProblemDetail toProblem(HttpStatusCode actualStatus) {
        return ApiProblem.of(actualStatus, name(), title, detail);
    }
}
