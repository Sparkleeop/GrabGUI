package io.github.sparkleeop.grabgui.capture;

/**
 * A user-facing failure while grabbing live client state.
 */
public class CaptureException extends Exception {
    public CaptureException(String message) {
        super(message);
    }

    public CaptureException(String message, Throwable cause) {
        super(message, cause);
    }
}
