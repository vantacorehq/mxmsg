package mxmsg;

public final class MxException extends RuntimeException {
    public final String code;

    public MxException(String code, String message) {
        super(code + ": " + message);
        this.code = code;
    }
}
