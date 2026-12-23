package com.telus.visyn.model.dto.space.analyze;

import lombok.Data;

import java.io.Serializable;

/**
 * 通用空间分析请求 DTO
 * 各个具体的请求类继承该类
 *
 */
@Data
public class SpaceAnalyzeRequest implements Serializable {

    /**
     * 空间 ID
     */
    private Long spaceId;

    /**
     * 是否查询公共图库
     */
    private boolean queryPublic;

    /**
     * 全空间分析 true->必须是管理员权限，false->只分析当前空间
     */
    private boolean queryAll;

    private static final long serialVersionUID = 1L;
}