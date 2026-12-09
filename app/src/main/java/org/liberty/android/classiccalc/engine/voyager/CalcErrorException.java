package org.liberty.android.classiccalc.engine.voyager;

/**
 * Unchecked signal carrying an authentic Voyager calculator error code ({@code 0..11}, or {@link #PR_ERROR}).
 */
public class CalcErrorException extends RuntimeException {
    public static final int PR_ERROR = 99;

    public final int errorCode;

    public CalcErrorException(int errorCode) {
        this.errorCode = errorCode;
    }
}
