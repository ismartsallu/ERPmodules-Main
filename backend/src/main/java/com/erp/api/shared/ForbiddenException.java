package com.erp.api.shared;

public class ForbiddenException extends RuntimeException {
    public ForbiddenException() {
        super("Not allowed for this scope");
    }

    public ForbiddenException(String message) {
        super(message);
    }
}
