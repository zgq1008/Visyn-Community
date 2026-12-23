package com.telus.visyn.exception;

/**
 * 远程资源可以访问，但图片质量或格式不满足保存要求。
 */
public class ImageQualityException extends RuntimeException {
    public ImageQualityException(String message) {
        super(message);
    }

    public ImageQualityException(String message, Throwable cause) {
        super(message, cause);
    }
}
