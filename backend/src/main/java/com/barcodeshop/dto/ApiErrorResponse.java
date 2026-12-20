package com.barcodeshop.dto;

import java.util.Map;

public record ApiErrorResponse(ErrorDetail error) {

    public record ErrorDetail(String code, String message, Map<String, String> details) {}

    public static ApiErrorResponse of(String code, String message, Map<String, String> details) {
        return new ApiErrorResponse(new ErrorDetail(code, message, details));
    }
}
