package com.digitalwallet.common.web;

import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns framework errors into the shared format. A service adds its own advice, with a higher
 * precedence, for business errors.
 */
@RestControllerAdvice
class CommonExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(CommonExceptionHandler.class);

    record InvalidField(String field, @Nullable String message) {}

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception) {
        log.error("Unhandled exception", exception);
        return CommonErrorCode.INTERNAL_ERROR.toProblem(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /** Every exception Spring MVC knows about ends up here, so the body has a single source. */
    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            @Nullable Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = CommonErrorCode.forStatus(status).toProblem(status);
        List<InvalidField> invalidFields = invalidFields(exception);
        if (!invalidFields.isEmpty()) {
            problem.setProperty("errors", invalidFields);
        }
        if (status.is5xxServerError()) {
            log.error("Request failed", exception);
        }
        return super.handleExceptionInternal(exception, problem, headers, status, request);
    }

    private static List<InvalidField> invalidFields(Exception exception) {
        return switch (exception) {
            case MethodArgumentNotValidException e -> fieldsOf(e.getBindingResult()).toList();
            case HandlerMethodValidationException e ->
                    e.getParameterValidationResults().stream()
                            .flatMap(CommonExceptionHandler::fieldsOf)
                            .toList();
            default -> List.of();
        };
    }

    private static Stream<InvalidField> fieldsOf(ParameterValidationResult result) {
        if (result instanceof ParameterErrors errors) {
            return errors.getFieldErrors().stream().map(CommonExceptionHandler::toInvalidField);
        }
        String name = String.valueOf(result.getMethodParameter().getParameterName());
        return result.getResolvableErrors().stream()
                .map(error -> new InvalidField(name, error.getDefaultMessage()));
    }

    private static Stream<InvalidField> fieldsOf(BindingResult result) {
        return result.getFieldErrors().stream().map(CommonExceptionHandler::toInvalidField);
    }

    private static InvalidField toInvalidField(FieldError error) {
        return new InvalidField(error.getField(), error.getDefaultMessage());
    }
}
