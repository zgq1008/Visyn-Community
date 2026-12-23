package com.telus.visyn.model.dto.picture;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
@Schema(description = "批量抓取并创建图片请求")
public class PictureUploadByBatchRequest implements Serializable {
    /**
     * 搜索词
     */
    @Schema(description = "搜索关键词", requiredMode = Schema.RequiredMode.REQUIRED, example = "自然风景")
    private String searchText;

    /**
     * 抓取数量
     */
    @Schema(description = "目标创建数量", defaultValue = "10", minimum = "1", maximum = "30")
    private Integer count = 10;

    /**
     * 搜索结果偏移量
     */
    @Schema(description = "搜索结果偏移量", defaultValue = "0", minimum = "0")
    private Integer offset = 0;

    /**
     * 图片名称前缀
     */
    @Schema(description = "图片名称前缀", example = "风景图片")
    private String namePrefix;

    /**
     * 本批次图片统一分类
     */
    @Schema(description = "本批次图片统一分类", example = "风景")
    private String category;

    /**
     * 本批次图片统一标签
     */
    @Schema(description = "本批次图片统一标签", example = "[\"高清\", \"自然\"]")
    private List<String> tags;

    /**
     * 最小图片宽度
     */
    @Schema(description = "允许保存的最小图片宽度", minimum = "1", example = "1920")
    private Integer minWidth;

    /**
     * 最小图片高度
     */
    @Schema(description = "允许保存的最小图片高度", minimum = "1", example = "1080")
    private Integer minHeight;

    private static final long serialVersionUID = 1L;
}
