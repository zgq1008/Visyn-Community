package com.telus.visyn.service.impl;

import cn.hutool.json.JSONUtil;
import com.telus.visyn.exception.DuplicatePictureSourceException;
import com.telus.visyn.exception.ImageQualityException;
import com.telus.visyn.manager.CosManager;
import com.telus.visyn.manager.upload.UrlPictureUpload;
import com.telus.visyn.model.dto.file.RemotePictureSource;
import com.telus.visyn.model.dto.file.UploadPictureResult;
import com.telus.visyn.model.dto.picture.PictureUploadBatchResult;
import com.telus.visyn.model.dto.picture.PictureUploadByBatchRequest;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.service.PictureBatchPersistenceService;
import com.telus.visyn.service.PictureSearchService;
import com.telus.visyn.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PictureServiceImplBatchTest {

    private PictureServiceImpl pictureService;
    private PictureSearchService pictureSearchService;
    private PictureBatchPersistenceService persistenceService;
    private UrlPictureUpload urlPictureUpload;
    private CosManager cosManager;
    private User loginUser;

    @BeforeEach
    void setUp() {
        pictureService = new PictureServiceImpl();
        pictureSearchService = mock(PictureSearchService.class);
        persistenceService = mock(PictureBatchPersistenceService.class);
        urlPictureUpload = mock(UrlPictureUpload.class);
        cosManager = mock(CosManager.class);
        UserService userService = mock(UserService.class);
        ReflectionTestUtils.setField(pictureService, "pictureSearchService", pictureSearchService);
        ReflectionTestUtils.setField(pictureService, "pictureBatchPersistenceService", persistenceService);
        ReflectionTestUtils.setField(pictureService, "urlPictureUpload", urlPictureUpload);
        ReflectionTestUtils.setField(pictureService, "cosManager", cosManager);
        ReflectionTestUtils.setField(pictureService, "userService", userService);

        loginUser = new User();
        loginUser.setId(1001L);
        loginUser.setUserRole("admin");
        when(userService.isAdmin(loginUser)).thenReturn(true);
        when(persistenceService.existsBySourceUrlHash(anyString())).thenReturn(false);
        when(urlPictureUpload.uploadPicture(any(RemotePictureSource.class), anyString()))
                .thenReturn(uploadResult("object/1.jpg"));
    }

    @Test
    void createsRequestedNumberOfPictures() {
        PictureUploadByBatchRequest request = request(2);
        when(pictureSearchService.searchOriginalUrls("自然风景", 0, 35))
                .thenReturn(List.of("https://img.example.com/1.jpg", "https://img.example.com/2.jpg"));

        PictureUploadBatchResult result = pictureService.uploadPictureByBatch(request, loginUser);

        assertThat(result.getCreatedCount()).isEqualTo(2);
        assertThat(result.getDuplicateCount()).isZero();
        assertThat(result.getQualityRejectedCount()).isZero();
        assertThat(result.getFailedCount()).isZero();
        verify(persistenceService, org.mockito.Mockito.times(2)).saveOne(any(Picture.class));
    }

    @Test
    void appliesSearchOffset() {
        PictureUploadByBatchRequest request = request(1);
        request.setOffset(20);
        when(pictureSearchService.searchOriginalUrls("自然风景", 20, 35))
                .thenReturn(List.of("https://img.example.com/20.jpg"));

        pictureService.uploadPictureByBatch(request, loginUser);

        verify(pictureSearchService).searchOriginalUrls("自然风景", 20, 35);
    }

    @Test
    void filtersExistingSourceUrl() {
        PictureUploadByBatchRequest request = request(1);
        when(pictureSearchService.searchOriginalUrls("自然风景", 0, 35))
                .thenReturn(List.of("https://img.example.com/duplicate.jpg"));
        when(pictureSearchService.searchOriginalUrls("自然风景", 35, 35))
                .thenReturn(List.of());
        when(persistenceService.existsBySourceUrlHash(anyString())).thenReturn(true);

        PictureUploadBatchResult result = pictureService.uploadPictureByBatch(request, loginUser);

        assertThat(result.getCreatedCount()).isZero();
        assertThat(result.getDuplicateCount()).isEqualTo(1);
        verify(urlPictureUpload, never()).uploadPicture(any(), anyString());
    }

    @Test
    void savesCleanCategoryAndTagsAsJson() {
        PictureUploadByBatchRequest request = request(1);
        request.setCategory("  风景  ");
        request.setTags(List.of(" 高清 ", "", "自然", "高清"));
        when(pictureSearchService.searchOriginalUrls("自然风景", 0, 35))
                .thenReturn(List.of("https://img.example.com/1.jpg"));
        ArgumentCaptor<Picture> pictureCaptor = ArgumentCaptor.forClass(Picture.class);

        pictureService.uploadPictureByBatch(request, loginUser);

        verify(persistenceService).saveOne(pictureCaptor.capture());
        Picture saved = pictureCaptor.getValue();
        assertThat(saved.getCategory()).isEqualTo("风景");
        assertThat(JSONUtil.toList(saved.getTags(), String.class)).containsExactly("高清", "自然");
        assertThat(saved.getSourceUrl()).isEqualTo("https://img.example.com/1.jpg");
        assertThat(saved.getSourceUrlHash()).hasSize(64);
    }

    @Test
    void rejectsLowResolutionAndContinues() {
        PictureUploadByBatchRequest request = request(1);
        request.setMinWidth(1920);
        request.setMinHeight(1080);
        when(pictureSearchService.searchOriginalUrls("自然风景", 0, 35)).thenReturn(List.of(
                "https://img.example.com/small.jpg", "https://img.example.com/good.jpg"));
        when(urlPictureUpload.uploadPicture(any(RemotePictureSource.class), anyString()))
                .thenThrow(new ImageQualityException("图片宽度低于最小要求"))
                .thenReturn(uploadResult("object/good.jpg"));

        PictureUploadBatchResult result = pictureService.uploadPictureByBatch(request, loginUser);

        assertThat(result.getQualityRejectedCount()).isEqualTo(1);
        assertThat(result.getCreatedCount()).isEqualTo(1);
    }

    @Test
    void uniqueIndexConflictIsCountedAsDuplicateAndObjectIsDeleted() {
        PictureUploadByBatchRequest request = request(1);
        when(pictureSearchService.searchOriginalUrls("自然风景", 0, 35))
                .thenReturn(List.of("https://img.example.com/race.jpg"));
        when(pictureSearchService.searchOriginalUrls("自然风景", 35, 35))
                .thenReturn(List.of());
        doThrow(new DuplicatePictureSourceException()).when(persistenceService).saveOne(any(Picture.class));

        PictureUploadBatchResult result = pictureService.uploadPictureByBatch(request, loginUser);

        assertThat(result.getDuplicateCount()).isEqualTo(1);
        assertThat(result.getFailedCount()).isZero();
        verify(cosManager).deleteObject("object/1.jpg");
    }

    @Test
    void oneFailureDoesNotStopOtherPictures() {
        PictureUploadByBatchRequest request = request(1);
        when(pictureSearchService.searchOriginalUrls("自然风景", 0, 35)).thenReturn(List.of(
                "https://img.example.com/fail.jpg", "https://img.example.com/success.jpg"));
        doAnswer(invocation -> {
            Picture picture = invocation.getArgument(0);
            if (picture.getSourceUrl().contains("fail")) {
                throw new IllegalStateException("database unavailable");
            }
            return null;
        }).when(persistenceService).saveOne(any(Picture.class));

        PictureUploadBatchResult result = pictureService.uploadPictureByBatch(request, loginUser);

        assertThat(result.getFailedCount()).isEqualTo(1);
        assertThat(result.getCreatedCount()).isEqualTo(1);
        verify(cosManager).deleteObject("object/1.jpg");
    }

    private PictureUploadByBatchRequest request(int count) {
        PictureUploadByBatchRequest request = new PictureUploadByBatchRequest();
        request.setSearchText("自然风景");
        request.setCount(count);
        request.setNamePrefix("风景图片");
        return request;
    }

    private UploadPictureResult uploadResult(String objectKey) {
        UploadPictureResult result = new UploadPictureResult();
        result.setObjectKey(objectKey);
        result.setUrl("https://cos.example.com/" + objectKey);
        result.setPicName("image");
        result.setPicSize(1000L);
        result.setPicWidth(1920);
        result.setPicHeight(1080);
        result.setPicScale(1.78);
        result.setPicFormat("jpg");
        return result;
    }
}
