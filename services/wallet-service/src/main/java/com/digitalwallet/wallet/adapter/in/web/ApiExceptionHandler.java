package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.common.web.ApiProblem;
import com.digitalwallet.common.web.CommonErrorCode;
import com.digitalwallet.wallet.domain.BusinessException;
import com.digitalwallet.wallet.domain.ErrorCode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** The only place that turns business errors into HTTP. Everything else goes to common-web. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final Counter lockTimeouts;

    ApiExceptionHandler(MeterRegistry meters) {
        this.lockTimeouts = meters.counter("wallet.lock.timeouts");
    }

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
            case LIMIT_EXCEEDED ->
                    rejected(code, "Limit exceeded", "Số tiền nằm ngoài hạn mức chuyển tiền.");
            case SELF_TRANSFER_NOT_ALLOWED ->
                    rejected(
                            code,
                            "Self transfer not allowed",
                            "Không thể chuyển tiền cho chính mình.");
            case WALLET_NOT_ACTIVE ->
                    rejected(code, "Wallet not active", "Ví nguồn hoặc ví đích không hoạt động.");
            case IDEMPOTENCY_KEY_REUSED ->
                    rejected(
                            code,
                            "Idempotency key reused",
                            "Khóa này đã được dùng cho một yêu cầu có nội dung khác.");
        };
    }

    /** Expected on a busy wallet. A deadlock is not, and falls through to the method below. */
    @ExceptionHandler
    ProblemDetail handle(CannotAcquireLockException exception) {
        lockTimeouts.increment();
        log.warn("Gave up waiting for a lock: {}", exception.getMessage());
        return CommonErrorCode.SERVICE_UNAVAILABLE.toProblem();
    }

    /** The transaction was rolled back, so the client may retry with the same key. */
    @ExceptionHandler({
        TransientDataAccessException.class,
        DataAccessResourceFailureException.class,
        CannotCreateTransactionException.class
    })
    ProblemDetail handleUnavailableDatabase(Exception exception) {
        log.error("Database cannot serve the request", exception);
        return CommonErrorCode.SERVICE_UNAVAILABLE.toProblem();
    }

    private static ProblemDetail rejected(ErrorCode code, String title, String detail) {
        return ApiProblem.of(HttpStatus.UNPROCESSABLE_CONTENT, code.name(), title, detail);
    }
}
