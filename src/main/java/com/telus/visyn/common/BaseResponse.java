package com.telus.visyn.common;


import com.telus.visyn.exception.ErrorCode;
import lombok.Data;

import java.io.Serializable;

/**
 * 全局统一返回结果类
 * @param <T>
 */
@Data
public class BaseResponse<T> implements Serializable {
    private int code;// 状态码

    private T data;// 返回数据

    private String message;// 提示信息

    public BaseResponse(int code, T data, String message) {
        this.code = code;
        this.data = data;
        this.message = message;
    }

    public BaseResponse(int code, T data) {
        this(code, data, "");
    }

    /**
     * 构造函数
     * @param errorCode 错误代码
     */
    public BaseResponse (ErrorCode errorCode){
        this(errorCode.getCode(), null, errorCode.getMessage());
    }
}
