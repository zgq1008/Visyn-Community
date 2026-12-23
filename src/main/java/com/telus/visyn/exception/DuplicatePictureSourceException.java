package com.telus.visyn.exception;

/**
 * 原始图片 URL 已存在（包括并发插入造成的唯一键冲突）。
 */
public class DuplicatePictureSourceException extends RuntimeException {
    public DuplicatePictureSourceException() {
        super("图片来源已存在");
    }
}
