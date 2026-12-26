package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.common.web.ApiProblem;
import com.digitalwallet.common.web.CommonErrorCode;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** The only place that turns business errors into HTTP. Everything else goes to common-web. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ApiExceptionHandler {

    @ExceptionHandler
    ProblemDetail handle(BusinessException exception) {
        ErrorCode code = exception.code();
        return switch (code) {
            case RESOURCE_NOT_FOUND -> CommonErrorCode.RESOURCE_NOT_FOUND.toProblem();
            case INSUFFICIENT_BALANCE ->
                    rejected(
                            code,
                            "Insufficient balance",
                            "Số dư khả dụng không đủ để thực hiện giao dịch.");
            case WALLET_NOT_ACTIVE ->
                    rejected(code, "Wallet not active", "Ví nguồn hoặc ví đích không hoạt động.");
            case IDEMPOTENCY_KEY_REUSED ->
                    rejected(
                            code,
                            "Idempotency key reused",
                            "Khóa này đã được dùng cho một yêu cầu có nội dung khác.");
        };
    }

    private static ProblemDetail rejected(ErrorCode code, String title, String detail) {
        return ApiProblem.of(HttpStatus.UNPROCESSABLE_CONTENT, code.name(), title, detail);
    }
}
