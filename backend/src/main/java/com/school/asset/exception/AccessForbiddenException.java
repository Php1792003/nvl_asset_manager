// backend/src/main/java/com/school/asset/exception/AccessForbiddenException.java
package com.school.asset.exception;

public class AccessForbiddenException extends RuntimeException {

    public AccessForbiddenException(String message) {
        super(message);
    }
}
