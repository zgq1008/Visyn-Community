package com.telus.visyn.model.dto.file;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 远程图片下载参数，仅在服务端内部使用。
 */
@Data
@AllArgsConstructor
public class RemotePictureSource {
    private String url;
    private Integer minWidth;
    private Integer minHeight;
}
