package com.storesync.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidStateException extends AppException {

    public InvalidStateException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "BUSINESS_RULE_VIOLATION", message);
    }
}
