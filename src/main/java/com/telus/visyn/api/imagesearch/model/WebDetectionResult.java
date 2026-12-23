package com.telus.visyn.api.imagesearch.model;

import java.util.List;

/**
 * Google Web Detection 结果
 * @param bestGuessLabels
 * @param fullMatchingImages
 * @param partialMatchingImages
 * @param visuallySimilarImages
 * @param pagesWithMatchingImages
 */
public record WebDetectionResult(
        List<String> bestGuessLabels,// 最佳猜测标签
        List<String> fullMatchingImages,// 完全匹配的图片
        List<String> partialMatchingImages,// 部分匹配的图片
        List<String> visuallySimilarImages,// 视觉上相似的图片
        List<String> pagesWithMatchingImages// 包含匹配图片的网页
) {
}
