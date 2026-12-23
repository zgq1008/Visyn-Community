package com.telus.visyn.exception;

import lombok.Data;
import lombok.Getter;

/**
 * 自定义业务异常类
 */
@Getter
public class BusinessException  extends  RuntimeException{
    /**
     * 错误码
     */
    private final int code;

    public BusinessException(int code, String message) {
        super(message);// 调用父类构造函数设置异常信息
        this.code = code;
    }

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }
}
