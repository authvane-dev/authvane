package com.company.uaa.controller.error;

import java.util.Collections;
import java.util.Map;
import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> properties;
    private final Long retryAfterSeconds;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.getTitle(), Collections.emptyMap(), null);
    }

    public ApiException(ErrorCode errorCode, String detail) {
        this(errorCode, detail, Collections.emptyMap(), null);
    }

    public ApiException(ErrorCode errorCode, String detail, Map<String, Object> properties) {
        this(errorCode, detail, properties, null);
    }

    public ApiException(ErrorCode errorCode, String detail, Long retryAfterSeconds) {
        this(errorCode, detail, Collections.emptyMap(), retryAfterSeconds);
    }

    public ApiException(
            ErrorCode errorCode,
            String detail,
            Map<String, Object> properties,
            Long retryAfterSeconds) {
        super(detail);
        this.errorCode = errorCode;
        this.properties = properties != null ? properties : Collections.emptyMap();
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
