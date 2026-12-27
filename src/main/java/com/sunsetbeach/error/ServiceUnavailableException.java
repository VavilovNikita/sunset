package com.sunsetbeach.error;

/** Something this request depends on is not available right now (503). The message is shown to the person as it is. */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message) {
        super(message);
    }
}
