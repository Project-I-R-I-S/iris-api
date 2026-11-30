package com.iris.common.exception;

/** A dependency we call (e.g. USDA FoodData Central) failed or timed out. Maps to 503. */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
