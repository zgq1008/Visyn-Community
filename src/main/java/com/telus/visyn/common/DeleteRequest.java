package com.telus.visyn.common;

import lombok.Data;

import java.io.Serializable;

/**
 * 通用删除请求类
 */
@Data
public class DeleteRequest implements Serializable {
    /**
     * id
     */
    private Long id;

    /**
     * 序列化版本号
     */
    private static final long  serialVersionUID = 1L;// 序列化版本号
}
