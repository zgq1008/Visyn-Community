package com.telus.visyn.controller;

import com.qcloud.cos.model.COSObject;
import com.qcloud.cos.model.COSObjectInputStream;
import com.qcloud.cos.utils.IOUtils;
import com.telus.visyn.api.imagesearch.GoogleWebDetectionService;
import com.telus.visyn.api.imagesearch.model.WebDetectionResult;
import com.telus.visyn.common.BaseResponse;
import com.telus.visyn.common.ResultUtils;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.manager.CosManager;
import com.telus.visyn.manager.auth.annotation.SaSpaceCheckPermission;
import com.telus.visyn.manager.auth.model.SpaceUserPermissionConstant;
import com.telus.visyn.model.dto.imagesearch.ImageSearchRequest;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.service.PictureService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;

/**
 * 图片搜索控制器
 */
@RestController
@RequestMapping("/image-search")
@RequiredArgsConstructor
@Slf4j
public class ImageSearchController {

    private final GoogleWebDetectionService webDetectionService;

    @Resource
    private UserService userService;
    @Resource
    private PictureService pictureService;
    @Resource
    private CosManager cosManager;


    @PostMapping("/google")
    public BaseResponse<WebDetectionResult> search(
            @Valid @RequestBody ImageSearchRequest searchRequest,
            HttpServletRequest request) {

        long pictureId = Long.parseLong(searchRequest.pictureId());

        User loginUser = userService.getLoginUser(request);

        Picture picture = pictureService.getById(pictureId);
        ThrowUtils.throwIf(picture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");

        // 校验用户是否有权搜索这张图片
        pictureService.checkPictureAuth(loginUser, picture);

        byte[] imageBytes = getPictureBytes(picture.getUrl());

        WebDetectionResult result =
                webDetectionService.search(imageBytes);

        return ResultUtils.success(result);
    }
    private byte[] getPictureBytes(String pictureUrl) {
        COSObjectInputStream inputStream = null;

        try {
            URI uri = URI.create(pictureUrl);

            // URL: https://xxx.cos.xxx.com/public/123/image.webp
            // COS Key: public/123/image.webp
            String objectKey = uri.getPath();
            if (objectKey.startsWith("/")) {
                objectKey = objectKey.substring(1);
            }

            COSObject cosObject = cosManager.getObject(objectKey);
            inputStream = cosObject.getObjectContent();

            return IOUtils.toByteArray(inputStream);
        } catch (Exception e) {
            log.error("读取搜索源图片失败，pictureUrl={}", pictureUrl, e);
            throw new BusinessException(
                    ErrorCode.SYSTEM_ERROR,
                    "读取搜索源图片失败"
            );
        } finally {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    log.warn("关闭 COS 图片流失败", e);
                }
            }
        }
    }
}