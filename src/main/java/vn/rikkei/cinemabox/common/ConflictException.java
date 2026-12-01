package vn.rikkei.cinemabox.common;

/** Ném ra khi tài nguyên bị xung đột (409 CONFLICT). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
