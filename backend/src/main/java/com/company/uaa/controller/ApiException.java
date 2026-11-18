package com.company.uaa.controller.error;

import java.util.Collections;
import java.util.Map;
import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> properties;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.getTitle(), Collections.emptyMap());
    }

    public ApiException(ErrorCode errorCode, String detail) {
        this(errorCode, detail, Collections.emptyMap());
    }

    public ApiException(ErrorCode errorCode, String detail, Map<String, Object> properties) {
        super(detail);
        this.errorCode = errorCode;
        this.properties = properties != null ? properties : Collections.emptyMap();
    }
}
