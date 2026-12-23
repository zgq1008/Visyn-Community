package com.telus.visyn.model.dto.picture;


import lombok.Data;

import java.io.Serializable;

/**
 * 图片上传请求 DTO
 */
@Data
public class PictureUploadRequest implements Serializable {
    /**
     * 图片 ID 用于修改图片信息
     */
    private Long id;
    private String fileUrl;
    private String picName;

    /**
     * 空间 id
     */
    private Long spaceId;
    private static final long serialVersionUID = 1L;
}
