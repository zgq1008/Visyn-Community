package com.telus.visyn.api.imagesearch;

import com.google.cloud.vision.v1.AnnotateImageRequest;
import com.google.cloud.vision.v1.AnnotateImageResponse;
import com.google.cloud.vision.v1.BatchAnnotateImagesResponse;
import com.google.cloud.vision.v1.Feature;
import com.google.cloud.vision.v1.Image;
import com.google.cloud.vision.v1.ImageAnnotatorClient;
import com.google.cloud.vision.v1.WebDetection;
import com.google.protobuf.ByteString;
import com.telus.visyn.api.imagesearch.model.WebDetectionResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;


/**
 * Google Web Detection 服务
 */
@Service
@RequiredArgsConstructor
public class GoogleWebDetectionService {

    private final ObjectProvider<ImageAnnotatorClient> imageAnnotatorClientProvider;

    public WebDetectionResult search(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new IllegalArgumentException("图片内容不能为空");
        }

        Image image = Image.newBuilder()
                .setContent(ByteString.copyFrom(imageBytes))
                .build();

        Feature feature = Feature.newBuilder()
                .setType(Feature.Type.WEB_DETECTION)
                .setMaxResults(20)
                .build();

        AnnotateImageRequest request = AnnotateImageRequest.newBuilder()
                .setImage(image)
                .addFeatures(feature)
                .build();

        ImageAnnotatorClient imageAnnotatorClient = imageAnnotatorClientProvider.getObject();
        BatchAnnotateImagesResponse batchResponse =
                imageAnnotatorClient.batchAnnotateImages(List.of(request));

        AnnotateImageResponse response = batchResponse.getResponses(0);

        if (response.hasError()) {
            throw new IllegalStateException(
                    "Google Vision 调用失败：" + response.getError().getMessage()
            );
        }

        WebDetection detection = response.getWebDetection();

        List<String> labels = detection.getBestGuessLabelsList()
                .stream()
                .map(WebDetection.WebLabel::getLabel)
                .toList();

        List<String> fullMatches = detection.getFullMatchingImagesList()
                .stream()
                .map(WebDetection.WebImage::getUrl)
                .toList();

        List<String> partialMatches = detection.getPartialMatchingImagesList()
                .stream()
                .map(WebDetection.WebImage::getUrl)
                .toList();

        List<String> similarImages = detection.getVisuallySimilarImagesList()
                .stream()
                .map(WebDetection.WebImage::getUrl)
                .toList();

        List<String> matchingPages = detection.getPagesWithMatchingImagesList()
                .stream()
                .map(WebDetection.WebPage::getUrl)
                .toList();

        return new WebDetectionResult(
                labels,
                fullMatches,
                partialMatches,
                similarImages,
                matchingPages
        );
    }
}
