package com.telus.visyn.exception;

/**
 * 异常处理工具类
 * 断言类
 */
public class ThrowUtils {

    /**
     * 抛出异常  条件满足时抛出异常
     * @param condition
     * @param runtimeException
     */
    public static void throwIf(boolean condition, RuntimeException runtimeException) {
        if (condition) {
            throw runtimeException;
        }
    }

    /**
     * 抛出异常  条件满足时抛出异常
     * @param condition
     * @param errorCode
     */
    public static void  throwIf(boolean condition, ErrorCode errorCode) {
        throwIf(condition, new BusinessException(errorCode));
    }

    /**
     * 抛出异常  条件满足时抛出异常
     * @param condition
     * @param errorCode
     * @param message
     */
    public static void  throwIf(boolean condition, ErrorCode errorCode,String message) {
        throwIf(condition, new BusinessException(errorCode, message));
    }
}
