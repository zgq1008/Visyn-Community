package com.telus.visyn.model.dto.imagesearch;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 图片搜索请求
 * @param pictureId 图片 ID
 */
public record ImageSearchRequest(
        @NotBlank
        @Pattern(regexp = "\\d+", message = "图片 ID 格式错误")
        String pictureId
) {

}