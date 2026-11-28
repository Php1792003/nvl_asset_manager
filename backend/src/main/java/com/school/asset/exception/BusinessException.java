// backend/src/main/java/com/school/asset/exception/BusinessException.java
package com.school.asset.exception;

public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }
}
