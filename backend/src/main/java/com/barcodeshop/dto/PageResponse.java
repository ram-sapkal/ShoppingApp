package com.barcodeshop.dto;

import java.util.List;

public record PageResponse<T>(List<T> data, Pagination pagination) {
    public record Pagination(int page, int limit, long totalItems, int totalPages) {}
}
