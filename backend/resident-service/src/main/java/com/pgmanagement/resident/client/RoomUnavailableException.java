package com.pgmanagement.resident.client;

/**
 * The Room Service could not be reached, failed, or the circuit is open. The outcome is unknown,
 * so callers must assume the bed may or may not have changed.
 */
public class RoomUnavailableException extends RuntimeException {

    public RoomUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
