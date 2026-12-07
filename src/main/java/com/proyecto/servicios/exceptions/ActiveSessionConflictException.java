package com.proyecto.servicios.exceptions;

public class ActiveSessionConflictException extends RuntimeException {

    private final Object data;

    public ActiveSessionConflictException(String message) {
        super(message);
        this.data = null;
    }

    public ActiveSessionConflictException(String message, Object data) {
        super(message);
        this.data = data;
    }

    public Object getData() {
        return data;
    }
}

