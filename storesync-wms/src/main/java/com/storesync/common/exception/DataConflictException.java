package com.storesync.common.exception;

import org.springframework.http.HttpStatus;

public class DataConflictException extends AppException {

    public DataConflictException(String message) {
        super(HttpStatus.CONFLICT, "DATA_CONFLICT", message);
    }
}
