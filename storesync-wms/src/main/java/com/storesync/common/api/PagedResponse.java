package com.storesync.common.api;

import org.springframework.data.domain.Page;

import java.util.List;

public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PagedResponse<T> from(Page<T> pageData) {
        return new PagedResponse<>(
                pageData.getContent(),
                pageData.getNumber(),
                pageData.getSize(),
                pageData.getTotalElements(),
                pageData.getTotalPages()
        );
    }

    public static <T> PagedResponse<T> fromList(List<T> allItems, int page, int size) {
        int totalElements = allItems.size();
        int start = page * size;
        int end = Math.min(start + size, totalElements);
        List<T> slice = start >= totalElements ? List.of() : allItems.subList(start, end);
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PagedResponse<>(slice, page, size, totalElements, totalPages);
    }
}
