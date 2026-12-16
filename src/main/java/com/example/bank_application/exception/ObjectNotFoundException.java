package com.example.bank_application.exception;

public class ObjectNotFoundException extends RuntimeException {

    public ObjectNotFoundException(String objectName, Long id) {
        super(objectName + " not found with id: " + id);
    }
}
