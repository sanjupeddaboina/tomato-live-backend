package com.tomato.live.common.exception;

import lombok.Getter;

@Getter
public class ConflictException extends RuntimeException {

    private final String code;

    public ConflictException(String message) {
        this("RESOURCE_CONFLICT", message);
    }

    public ConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

}