// backend/src/main/java/com/school/asset/exception/ResourceNotFoundException.java
package com.school.asset.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
