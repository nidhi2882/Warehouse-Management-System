package com.storesync.common.api;

import com.storesync.common.exception.AppException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

public final class PaginationUtils {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private PaginationUtils() {
    }

    public static Pageable toPageable(Integer page, Integer size) {
        int safePage = (page == null) ? DEFAULT_PAGE : page;
        int safeSize = (size == null) ? DEFAULT_SIZE : size;
        if (safePage < 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Page index must be 0 or greater");
        }
        if (safeSize < 1 || safeSize > MAX_SIZE) {
            throw new AppException(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                    "Page size must be between 1 and " + MAX_SIZE);
        }
        return PageRequest.of(safePage, safeSize);
    }
}
