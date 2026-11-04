package kz.sdu.dormfix.exception;

import org.springframework.http.HttpStatus;

/** Business error with an HTTP status and a message shown to the user. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    /** Optional: the request field this error is about, so the form can show it next to that field. */
    private String field;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }

    public String getField() { return field; }

    public ApiException forField(String field) {
        this.field = field;
        return this;
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, what + " not found");
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, message);
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, message);
    }
}
