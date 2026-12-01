package vn.rikkei.cinemabox.booking;

/** Ném ra khi trạng thái vé không hợp lệ cho thao tác hiện tại (409 INVALID_STATE). */
public class InvalidStateException extends RuntimeException {

    public InvalidStateException(String message) {
        super(message);
    }
}
