package com.telus.visyn.model.dto.picture;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

@Data
@Schema(description = "批量创建图片结果")
public class PictureUploadBatchResult implements Serializable {

    @Schema(description = "成功创建数量", example = "8")
    private int createdCount;

    @Schema(description = "因原始图片 URL 重复而跳过的数量", example = "3")
    private int duplicateCount;

    @Schema(description = "因尺寸、格式、类型或大小不符合要求而跳过的数量", example = "4")
    private int qualityRejectedCount;

    @Schema(description = "下载、上传或保存失败的数量", example = "2")
    private int failedCount;

    public void incrementCreatedCount() {
        createdCount++;
    }

    public void incrementDuplicateCount() {
        duplicateCount++;
    }

    public void incrementQualityRejectedCount() {
        qualityRejectedCount++;
    }

    public void incrementFailedCount() {
        failedCount++;
    }

    private static final long serialVersionUID = 1L;
}
