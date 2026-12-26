package com.digitalwallet.wallet.domain;

/** A request the business rules turn down. Rolls the transaction back; it is not a system fault. */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode code;

    public BusinessException(ErrorCode code) {
        super(code.name());
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
