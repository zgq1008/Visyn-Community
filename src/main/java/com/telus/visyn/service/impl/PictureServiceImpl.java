package com.telus.visyn.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.telus.visyn.api.aliyunai.AliYunAiApi;
import com.telus.visyn.api.aliyunai.model.CreateOutPaintingTaskRequest;
import com.telus.visyn.api.aliyunai.model.CreateOutPaintingTaskResponse;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.DuplicatePictureSourceException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ImageQualityException;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.manager.CosManager;
import com.telus.visyn.manager.NotificationFactory;
import com.telus.visyn.manager.PictureListCacheManager;
import com.telus.visyn.manager.upload.FilePictureUpload;
import com.telus.visyn.manager.upload.PictureUploadTemplate;
import com.telus.visyn.manager.upload.UrlPictureUpload;
import com.telus.visyn.model.dto.picture.*;
import com.telus.visyn.model.dto.file.UploadPictureResult;
import com.telus.visyn.model.dto.file.RemotePictureSource;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.PictureReviewStatusEnum;
import com.telus.visyn.model.vo.PictureVO;
import com.telus.visyn.model.vo.UserVO;
import com.telus.visyn.service.*;
import com.telus.visyn.mapper.PictureMapper;
import com.telus.visyn.util.PictureSourceUrlUtils;
import com.telus.visyn.utils.ColorSimilarUtils;
import com.telus.visyn.utils.ColorTransformUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;


import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

/**
* @author ASUS
* @description 针对表【picture(图片)】的数据库操作Service实现
* @createDate 2026-08-29 09:18:24
*/
@Service
@Slf4j
public class PictureServiceImpl extends ServiceImpl<PictureMapper, Picture>
    implements PictureService{

    @Resource
    private CosManager cosManager;
    @Resource
    private UserService userService;

    @Resource
    private FilePictureUpload filePictureUpload;

    @Resource
    private UrlPictureUpload urlPictureUpload;
    @Resource
    private PictureSearchService pictureSearchService;
    @Resource
    private PictureBatchPersistenceService pictureBatchPersistenceService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private PictureListCacheManager pictureListCacheManager;

    @Resource
    private UserNotificationService userNotificationService;

    @Resource
    private NotificationFactory notificationFactory;

    private static final int MAX_BATCH_COUNT = 30;
    private static final int SEARCH_PAGE_SIZE = 35;
    private static final int MAX_SEARCH_ATTEMPTS = 5;
    private static final int MAX_CATEGORY_LENGTH = 64;
    private static final int MAX_TAG_COUNT = 10;
    private static final int MAX_TAG_LENGTH = 32;
    @Autowired
    private AliYunAiApi aliYunAiApi;

    /**
     * 上传图片
     * @param  inputSource
     * @param pictureUploadRequest
     * @param loginUser
     * @return
     */
    @Override
    public PictureVO uploadPicture(Object inputSource, PictureUploadRequest pictureUploadRequest, User loginUser) {
        //校验参数
        ThrowUtils.throwIf(loginUser==null, ErrorCode.NO_AUTH_ERROR);
        //校验空间是否存在
        Long spaceId = pictureUploadRequest == null ? null : pictureUploadRequest.getSpaceId();
        if(spaceId!=null) {
            Space space = spaceService.getById(spaceId);
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
//            //校验是否由空间的权限
//            if(!space.getUserId().equals(loginUser.getId()) ) {
//                throw new BusinessException(ErrorCode.NO_AUTH_ERROR,"无权限上传图片到该空间");
//            }

                // 校验额度
                if (space.getTotalCount() >= space.getMaxCount()) {
                    throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间条数不足");
                }
                if (space.getTotalSize() >= space.getMaxSize()) {
                    throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间大小不足");
                }
        }

        //判断时新增还是删除
        Long pictureId=null;
        Picture oldPicture = null;
        if(pictureUploadRequest!=null) {
            pictureId = pictureUploadRequest.getId();
        }
        //如果是更新图片，则判断图片是否存在
        if(pictureId!=null) {
            oldPicture = this.getById(pictureId);
            ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");
//            //仅本人或者管理员可编辑图片
//            if(!oldPicture.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
//                throw new BusinessException(ErrorCode.NO_AUTH_ERROR,"无权限编辑图片");
//            }
            //校验空间是否一致
            //没传spaceId则使用旧的spaceId
            if(spaceId==null) {
                if(oldPicture.getSpaceId()!=null) {
                    spaceId=oldPicture.getSpaceId();
                }
            }else{
                if(!ObjUtil.equal(oldPicture.getSpaceId(), spaceId)) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR,"空间不一致");
                }
            }
        }
        //上传图片
        //按照空间划分目录
        String uploadPathPrefix;
        if(spaceId==null){
            uploadPathPrefix=String.format("public/%s",loginUser.getId());
        }
        else{
            uploadPathPrefix=String.format("space/%s",spaceId);
        }
        //根据输入源类型选择上传方式
        PictureUploadTemplate pictureUploadTemplate= filePictureUpload;
        if(inputSource instanceof String){
            pictureUploadTemplate=urlPictureUpload;
        }
        UploadPictureResult uploadPictureResult=pictureUploadTemplate.uploadPicture(inputSource,uploadPathPrefix);
        //构造要入库的图片信息
        Picture picture=new Picture();
        picture.setSpaceId(spaceId);//设置空间ID
        BeanUtil.copyProperties(uploadPictureResult,picture);//将上传结果复制到图片实体类中
        picture.setThumbnailUrl(uploadPictureResult.getThumbnailUrl());
        //支持外层传入图片名称，优先使用外层传入的名称
        String picName=uploadPictureResult.getPicName();
        if(pictureUploadRequest!=null && StrUtil.isNotBlank(pictureUploadRequest.getPicName())) {
            picName=pictureUploadRequest.getPicName();
        }
        picture.setName(picName);//设置图片名称
        picture.setUserId(loginUser.getId());//设置用户ID
        picture.setPicColor(ColorTransformUtils.getStandardColor(uploadPictureResult.getPicColor()));//设置图片主色调
        //补充审核参数
        this.fileReviewParams(picture,loginUser);
        //操作数据库
        if(pictureId!=null) {
            picture.setId(pictureId);
            picture.setUserId(loginUser.getId());
        }
        Picture pictureBeforeUpdate = oldPicture;
        try {
            // 图片入库和空间额度更新必须在同一个事务中完成
            Long finalSpaceId = spaceId;
            long oldPicSize = pictureBeforeUpdate == null || pictureBeforeUpdate.getPicSize() == null
                    ? 0L : pictureBeforeUpdate.getPicSize();
            long newPicSize = picture.getPicSize() == null ? 0L : picture.getPicSize();
            long sizeDelta = newPicSize - oldPicSize;
            long countDelta = pictureBeforeUpdate == null ? 1L : 0L;

            Boolean transactionResult = transactionTemplate.execute(status -> {
                boolean saved = this.saveOrUpdate(picture);
                ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "图片上传失败");
                if (finalSpaceId != null) {
                    boolean update = spaceService.lambdaUpdate()
                            .eq(Space::getId, finalSpaceId)
                            .setSql("totalSize = totalSize + (" + sizeDelta + ")")
                            .setSql("totalCount = totalCount + " + countDelta)
                            .update();
                    ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "额度更新失败");
                }
                return true;
            });
            ThrowUtils.throwIf(!Boolean.TRUE.equals(transactionResult),
                    ErrorCode.OPERATION_ERROR, "图片上传失败");

        } catch (RuntimeException e) {
            cleanupUploadedObject(uploadPictureResult);
            throw e;
        }
        // 数据库事务成功后再清理旧文件；清理失败时不能删除本次新上传的文件
        if (pictureBeforeUpdate != null) {
            this.clearPictureFile(pictureBeforeUpdate);
        }
        PictureVO pictureVO=new PictureVO();
        BeanUtil.copyProperties(picture,pictureVO);//将图片实体类复制到VO类
        return pictureVO;
    }

    /**
     * 根据图片查询请求对象构建查询条件
     * @param pictureQueryRequest 图片查询请求对象
     * @return
     */
    @Override
    public QueryWrapper<Picture> getQueryWrapper(PictureQueryRequest pictureQueryRequest) {
        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
        if (pictureQueryRequest == null) {
            return queryWrapper;
        }
        // 从对象中取值
        Long id = pictureQueryRequest.getId();
        String name = pictureQueryRequest.getName();
        String introduction = pictureQueryRequest.getIntroduction();
        String category = pictureQueryRequest.getCategory();
        List<String> tags = pictureQueryRequest.getTags();
        Long picSize = pictureQueryRequest.getPicSize();
        Integer picWidth = pictureQueryRequest.getPicWidth();
        Integer picHeight = pictureQueryRequest.getPicHeight();
        Double picScale = pictureQueryRequest.getPicScale();
        String picFormat = pictureQueryRequest.getPicFormat();
        String searchText = pictureQueryRequest.getSearchText();
        Long userId = pictureQueryRequest.getUserId();
        Integer reviewStatus = pictureQueryRequest.getReviewStatus();
        String reviewMessage = pictureQueryRequest.getReviewMessage();
        Long reviewerId = pictureQueryRequest.getReviewerId();
        String sortField = pictureQueryRequest.getSortField();
        String sortOrder = pictureQueryRequest.getSortOrder();
        Long spaceId = pictureQueryRequest.getSpaceId();
        boolean nullSpaceId = pictureQueryRequest.isNullSpaceId();
        Date startEditTime = pictureQueryRequest.getStartEditTime();
        Date endEditTime = pictureQueryRequest.getEndEditTime();

        // 从多字段中搜索
        if (StrUtil.isNotBlank(searchText)) {
            // 需要拼接查询条件
            queryWrapper.and(qw -> qw.like("name", searchText)
                    .or()
                    .like("introduction", searchText)
            );
        }

        queryWrapper.eq(ObjUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjUtil.isNotEmpty(spaceId), "spaceId", spaceId);
        queryWrapper.isNull(nullSpaceId, "spaceId");
        queryWrapper.like(StrUtil.isNotBlank(name), "name", name);
        queryWrapper.like(StrUtil.isNotBlank(introduction), "introduction", introduction);
        queryWrapper.like(StrUtil.isNotBlank(picFormat), "picFormat", picFormat);
        queryWrapper.eq(StrUtil.isNotBlank(category), "category", category);
        queryWrapper.eq(ObjUtil.isNotEmpty(picWidth), "picWidth", picWidth);
        queryWrapper.eq(ObjUtil.isNotEmpty(picHeight), "picHeight", picHeight);
        queryWrapper.eq(ObjUtil.isNotEmpty(picSize), "picSize", picSize);
        queryWrapper.eq(ObjUtil.isNotEmpty(picScale), "picScale", picScale);
        queryWrapper.eq(ObjUtil.isNotEmpty(reviewStatus), "reviewStatus", reviewStatus);
        queryWrapper.like(StrUtil.isNotBlank(reviewMessage), "reviewMessage", reviewMessage);
        queryWrapper.eq(ObjUtil.isNotEmpty(reviewerId), "reviewerId", reviewerId);
        queryWrapper.ge(ObjUtil.isNotEmpty(startEditTime), "editTime", startEditTime);
        queryWrapper.le(ObjUtil.isNotEmpty(endEditTime), "editTime", endEditTime);

        // JSON 数组查询
        if (CollUtil.isNotEmpty(tags)) {
            /* and (tag like "%\....\%" and tag like "%\....\%" ) */
            for (String tag : tags) {
                queryWrapper.like("tags", "\"" + tag + "\"");
            }
        }

        // 排序
        queryWrapper.orderBy(StrUtil.isNotEmpty(sortField), sortOrder.equals("ascend"), sortField);
        return queryWrapper;
    }

    /**
     * 获取单条图片VO
     */
    @Override
    public PictureVO getPictureVO(Picture picture, HttpServletRequest request) {
        // 对象转封装类
        PictureVO pictureVO = PictureVO.objToVo(picture);
        // 关联查询用户信息
        Long userId = picture.getUserId();
        if (userId != null && userId > 0) {
            User user = userService.getById(userId);
            UserVO userVO = userService.getUserVO(user);
            pictureVO.setUser(userVO);
        }
        return pictureVO;
    }

    /**
     * 分页获取图片封装
     */
    @Override
    public Page<PictureVO> getPictureVOPage(Page<Picture> picturePage, HttpServletRequest request) {
        //将分页中的记录取出 转换成VO对象
        List<Picture> pictureList = picturePage.getRecords();
        Page<PictureVO> pictureVOPage = new Page<>(picturePage.getCurrent(), picturePage.getSize(), picturePage.getTotal());
        if (CollUtil.isEmpty(pictureList)) {
            return pictureVOPage;
        }
        // 对象列表 => 封装对象列表
        List<PictureVO> pictureVOList = pictureList.stream()
                .map(PictureVO::objToVo)
                .collect(Collectors.toList());

        // 1. 关联查询用户信息
        Set<Long> userIdSet = pictureList.stream()
                .map(Picture::getUserId)
                .collect(Collectors.toSet());
        Map<Long, List<User>> userIdUserListMap = userService.listByIds(userIdSet).stream()
                .collect(Collectors.groupingBy(User::getId));

        // 2. 填充信息
        pictureVOList.forEach(pictureVO -> {
            Long userId = pictureVO.getUserId();
            User user = null;
            if (userIdUserListMap.containsKey(userId)) {
                user = userIdUserListMap.get(userId).get(0);
            }
            pictureVO.setUser(userService.getUserVO(user));
        });

        pictureVOPage.setRecords(pictureVOList);
        return pictureVOPage;
    }

    /**
     * 校验图片对象
     *  用于新增或修改时校验参数是否合法
     * @param picture
     */
    @Override
    public void validPicture(Picture picture) {
        ThrowUtils.throwIf(picture == null, ErrorCode.PARAMS_ERROR);
        // 从对象中取值
        Long id = picture.getId();
        String url = picture.getUrl();
        String introduction = picture.getIntroduction();

        // 修改数据时，id 不能为空，有参数则校验
        ThrowUtils.throwIf(ObjUtil.isNull(id), ErrorCode.PARAMS_ERROR, "id 不能为空");

        if (StrUtil.isNotBlank(url)) {
            ThrowUtils.throwIf(url.length() > 1024, ErrorCode.PARAMS_ERROR, "url 过长");
        }
        if (StrUtil.isNotBlank(introduction)) {
            ThrowUtils.throwIf(introduction.length() > 800, ErrorCode.PARAMS_ERROR, "简介过长");
        }
    }

    /**
     * 图片审核
     * @param pictureReviewRequest
     * @param loginUser
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void doPictureReview(PictureReviewRequest pictureReviewRequest, User loginUser) {
        ThrowUtils.throwIf(pictureReviewRequest == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NO_AUTH_ERROR);
        Long id = pictureReviewRequest.getId();
        Integer reviewStatus = pictureReviewRequest.getReviewStatus();
        String reviewMessage = StrUtil.trim(pictureReviewRequest.getReviewMessage());
        PictureReviewStatusEnum reviewStatusEnum = PictureReviewStatusEnum.getEnumValue(reviewStatus);
        ThrowUtils.throwIf(id == null || id <= 0
                        || reviewStatusEnum == null
                        || reviewStatusEnum == PictureReviewStatusEnum.REVIEWING,
                ErrorCode.PARAMS_ERROR, "审核状态只能为通过或拒绝");
        ThrowUtils.throwIf(reviewStatusEnum == PictureReviewStatusEnum.REJECT
                        && StrUtil.isBlank(reviewMessage),
                ErrorCode.PARAMS_ERROR, "审核拒绝原因不能为空");

        Picture oldPicture = this.getById(id);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR);
        ThrowUtils.throwIf(!Objects.equals(oldPicture.getReviewStatus(),
                        PictureReviewStatusEnum.REVIEWING.getValue()),
                ErrorCode.OPERATION_ERROR, "图片已经被审核");

        Date reviewTime = new Date();
        boolean result = this.lambdaUpdate()
                .eq(Picture::getId, id)
                .eq(Picture::getReviewStatus, PictureReviewStatusEnum.REVIEWING.getValue())
                .set(Picture::getReviewStatus, reviewStatusEnum.getValue())
                .set(Picture::getReviewMessage, reviewMessage)
                .set(Picture::getReviewerId, loginUser.getId())
                .set(Picture::getReviewTime, reviewTime)
                .update();
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "图片已经被其他管理员审核");

        userNotificationService.createNotification(notificationFactory.pictureReview(
                oldPicture, loginUser, reviewStatusEnum, reviewMessage, reviewTime));
    }

    /**
     * 设置图片审核参数
     * @param picture
     * @param loginUser
     */
    @Override
    public void fileReviewParams(Picture picture, User loginUser){
        if(userService.isAdmin(loginUser)) {
            //管理员可直接审核通过
            picture.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
            picture.setReviewerId(loginUser.getId());
            picture.setReviewMessage("管理员自动通过");
            picture.setReviewTime(new Date());
        } else{
            //普通用户上传或者编辑图片需要审核
            picture.setReviewStatus(PictureReviewStatusEnum.REVIEWING.getValue());

        }
    }

    @Override
    public PictureUploadBatchResult uploadPictureByBatch(PictureUploadByBatchRequest request, User loginUser) {
        BatchParameters parameters = validateAndNormalizeBatchRequest(request, loginUser);
        PictureUploadBatchResult result = new PictureUploadBatchResult();
        Set<String> seenHashes = new LinkedHashSet<>();
        int searchOffset = parameters.offset();

        for (int fetchAttempt = 0;
             fetchAttempt < MAX_SEARCH_ATTEMPTS && result.getCreatedCount() < parameters.count();
             fetchAttempt++) {
            List<String> originalUrls = pictureSearchService.searchOriginalUrls(
                    parameters.searchText(), searchOffset, SEARCH_PAGE_SIZE);
            if (CollUtil.isEmpty(originalUrls)) {
                break;
            }
            searchOffset += SEARCH_PAGE_SIZE;
            for (String originalUrl : originalUrls) {
                if (result.getCreatedCount() >= parameters.count()) {
                    break;
                }
                processBatchCandidate(originalUrl, parameters, loginUser, seenHashes, result);
            }
        }
        return result;
    }

    private void processBatchCandidate(String originalUrl, BatchParameters parameters, User loginUser,
                                       Set<String> seenHashes, PictureUploadBatchResult result) {
        String sourceUrlHash = null;
        try {
            String normalizedSourceUrl = PictureSourceUrlUtils.normalize(originalUrl);
            ThrowUtils.throwIf(normalizedSourceUrl.length() > 2048, ErrorCode.PARAMS_ERROR, "图片来源地址过长");
            sourceUrlHash = PictureSourceUrlUtils.sha256(normalizedSourceUrl);
            if (!seenHashes.add(sourceUrlHash)
                    || pictureBatchPersistenceService.existsBySourceUrlHash(sourceUrlHash)) {
                result.incrementDuplicateCount();
                return;
            }

            RemotePictureSource source = new RemotePictureSource(
                    normalizedSourceUrl, parameters.minWidth(), parameters.minHeight());
            String uploadPathPrefix = String.format("public/%s", loginUser.getId());
            UploadPictureResult uploadResult = urlPictureUpload.uploadPicture(source, uploadPathPrefix);
            Picture picture = buildBatchPicture(uploadResult, normalizedSourceUrl, sourceUrlHash,
                    parameters, loginUser);
            try {
                pictureBatchPersistenceService.saveOne(picture);
            } catch (RuntimeException e) {
                cleanupUploadedObject(uploadResult);
                throw e;
            }
            result.incrementCreatedCount();
            log.info("批量图片创建成功，pictureId={}，sourceHash={}", picture.getId(), sourceUrlHash);
        } catch (DuplicatePictureSourceException e) {
            result.incrementDuplicateCount();
            log.info("批量图片来源重复，sourceHash={}", sourceUrlHash);
        } catch (ImageQualityException e) {
            result.incrementQualityRejectedCount();
            log.info("批量图片质量校验未通过，sourceHash={}，reason={}", sourceUrlHash, e.getMessage());
        } catch (Exception e) {
            result.incrementFailedCount();
            log.warn("批量图片单项处理失败，sourceHash={}", sourceUrlHash, e);
        }
    }

    /**
     * 构建批量创建的图片对象
     * @param uploadResult
     * @param normalizedSourceUrl
     * @param sourceUrlHash
     * @param parameters
     * @param loginUser
     * @return
     */
    private Picture buildBatchPicture(UploadPictureResult uploadResult, String normalizedSourceUrl,
                                      String sourceUrlHash, BatchParameters parameters, User loginUser) {
        Picture picture = new Picture();
        BeanUtil.copyProperties(uploadResult, picture);
        picture.setName(parameters.namePrefix() + (parameters.nextPictureNumber()));
        picture.setCategory(parameters.category());
        picture.setTags(parameters.tags().isEmpty() ? null : JSONUtil.toJsonStr(parameters.tags()));
        picture.setSourceUrl(normalizedSourceUrl);
        picture.setSourceUrlHash(sourceUrlHash);
        picture.setUserId(loginUser.getId());
        fileReviewParams(picture, loginUser);
        return picture;
    }

    private BatchParameters validateAndNormalizeBatchRequest(PictureUploadByBatchRequest request, User loginUser) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NO_AUTH_ERROR);
        String searchText = StrUtil.trim(request.getSearchText());
        ThrowUtils.throwIf(StrUtil.isBlank(searchText), ErrorCode.PARAMS_ERROR, "搜索关键词不能为空");
        ThrowUtils.throwIf(searchText.length() > 100, ErrorCode.PARAMS_ERROR, "搜索关键词过长");

        int count = request.getCount() == null ? 10 : request.getCount();
        int offset = request.getOffset() == null ? 0 : request.getOffset();
        ThrowUtils.throwIf(count < 1 || count > MAX_BATCH_COUNT,
                ErrorCode.PARAMS_ERROR, "目标创建数量必须在 1 到 30 之间");
        ThrowUtils.throwIf(offset < 0, ErrorCode.PARAMS_ERROR, "搜索偏移量不能小于 0");
        ThrowUtils.throwIf(request.getMinWidth() != null && request.getMinWidth() <= 0,
                ErrorCode.PARAMS_ERROR, "最小宽度必须大于 0");
        ThrowUtils.throwIf(request.getMinHeight() != null && request.getMinHeight() <= 0,
                ErrorCode.PARAMS_ERROR, "最小高度必须大于 0");

        String namePrefix = StrUtil.trim(request.getNamePrefix());
        if (StrUtil.isBlank(namePrefix)) {
            namePrefix = searchText;
        }
        ThrowUtils.throwIf(namePrefix.length() > 100, ErrorCode.PARAMS_ERROR, "图片名称前缀过长");

        String category = StrUtil.trim(request.getCategory());
        ThrowUtils.throwIf(StrUtil.isNotBlank(category) && category.length() > MAX_CATEGORY_LENGTH,
                ErrorCode.PARAMS_ERROR, "分类名称过长");
        if (StrUtil.isBlank(category)) {
            category = null;
        }

        LinkedHashSet<String> tagSet = new LinkedHashSet<>();
        if (request.getTags() != null) {
            for (String rawTag : request.getTags()) {
                String tag = StrUtil.trim(rawTag);
                if (StrUtil.isBlank(tag)) {
                    continue;
                }
                ThrowUtils.throwIf(tag.length() > MAX_TAG_LENGTH,
                        ErrorCode.PARAMS_ERROR, "单个标签长度不能超过 32");
                tagSet.add(tag);
            }
        }
        ThrowUtils.throwIf(tagSet.size() > MAX_TAG_COUNT,
                ErrorCode.PARAMS_ERROR, "标签数量不能超过 10");
        List<String> tags = new ArrayList<>(tagSet);
        ThrowUtils.throwIf(JSONUtil.toJsonStr(tags).length() > 512,
                ErrorCode.PARAMS_ERROR, "标签内容过长");

        return new BatchParameters(searchText, count, offset, namePrefix, category, tags,
                request.getMinWidth(), request.getMinHeight());
    }

    private void cleanupUploadedObject(UploadPictureResult uploadResult) {
        if (uploadResult == null || StrUtil.isBlank(uploadResult.getObjectKey())) {
            return;
        }
        try {
            cosManager.deleteObject(uploadResult.getObjectKey());
        } catch (Exception cleanupException) {
            log.error("对象存储补偿删除失败，objectKey={}", uploadResult.getObjectKey(), cleanupException);
        }
    }

    private static final class BatchParameters {
        private final String searchText;
        private final int count;
        private final int offset;
        private final String namePrefix;
        private final String category;
        private final List<String> tags;
        private final Integer minWidth;
        private final Integer minHeight;
        private int pictureSequence;

        private BatchParameters(String searchText, int count, int offset, String namePrefix,
                                String category, List<String> tags, Integer minWidth, Integer minHeight) {
            this.searchText = searchText;
            this.count = count;
            this.offset = offset;
            this.namePrefix = namePrefix;
            this.category = category;
            this.tags = tags;
            this.minWidth = minWidth;
            this.minHeight = minHeight;
        }

        private String searchText() { return searchText; }
        private int count() { return count; }
        private int offset() { return offset; }
        private String namePrefix() { return namePrefix; }
        private String category() { return category; }
        private List<String> tags() { return tags; }
        private Integer minWidth() { return minWidth; }
        private Integer minHeight() { return minHeight; }
        private int nextPictureNumber() { return ++pictureSequence; }
    }

    /**
     * 清理图片文件
     * 数据库删除图片记录后，调用此方法清理对象存储上的图片
     * @param oldPicture
     */
    @Override
    @Async
    public void clearPictureFile(Picture oldPicture) {
        //图片是否被多条记录引用
        String pictureUrl=oldPicture.getUrl();
        Long count = this.lambdaQuery().eq(Picture::getUrl, pictureUrl).count();
        if(count>1){
            //图片被多条记录引用，不删除对象存储上的图片文件
            return;
        }//删除对象存储上的图片文件
        cosManager.deleteObject(oldPicture.getUrl());
        //删除缩略图
        String thumbnailUrl=oldPicture.getThumbnailUrl();
        if(StrUtil.isNotBlank(thumbnailUrl)){
            cosManager.deleteObject(thumbnailUrl);
        }
    }


    /**
     * 删除图片
     * @param pictureId
     * @param loginUser
     */
    @Override
    public void deletePicture(long pictureId, User loginUser) {
        ThrowUtils.throwIf(pictureId <= 0, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NO_AUTH_ERROR);
        // 判断是否存在
        Picture oldPicture = this.getById(pictureId);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR);
        // 校验权限
        //checkPictureAuth(loginUser, oldPicture);
        // 开启事务
        transactionTemplate.execute(status -> {
            // 操作数据库
            boolean result = this.removeById(pictureId);
            ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
            // 释放额度
            Long spaceId = oldPicture.getSpaceId();
            if (spaceId != null) {
                boolean update = spaceService.lambdaUpdate()
                        .eq(Space::getId, spaceId)
                        .setSql("totalSize = totalSize - " + oldPicture.getPicSize())
                        .setSql("totalCount = totalCount - 1")
                        .update();
                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "额度更新失败");
            }
            return true;
        });

        // 数据库事务成功后，使 Caffeine 和 Redis 中的图片列表缓存失效
        pictureListCacheManager.invalidateAll();

        // 异步清理文件
        this.clearPictureFile(oldPicture);
    }

    /**
     * 编辑图片
     * @param pictureEditRequest
     * @param loginUser
     */
    @Override
    public void editPicture(PictureEditRequest pictureEditRequest, User loginUser) {
        // DTO转实体
        Picture picture = new Picture();
        BeanUtils.copyProperties(pictureEditRequest, picture);
        // list转json字符串
        picture.setTags(JSONUtil.toJsonStr(pictureEditRequest.getTags()));
        // 设置编辑时间
        picture.setEditTime(new Date());
        // 数据校验
        this.validPicture(picture);
        //补充审核参数
        this.fileReviewParams(picture,loginUser);
        // 判断是否存在
        long id = pictureEditRequest.getId();
        Picture oldPicture = this.getById(id);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR);
        // 仅本人或管理员可编辑
        //校验权限
        //this.checkPictureAuth(loginUser, oldPicture);
        // 操作数据库
        boolean result = this.updateById(picture);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
    }


    /**
     * 校验空间图片权限
     * @param loginUser
     * @param picture
     */
    public void checkPictureAuth(User loginUser, Picture picture){
        Long spaceId = picture.getSpaceId();
        if (spaceId == null) {
            // 公共图库，仅本人或管理员可操作
            if (!picture.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
            }
        } else {
            // 私有空间，仅空间管理员可操作
            if (!picture.getUserId().equals(loginUser.getId())) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
            }
        }
    }

    /**
     * 根据颜色搜索图片
     * @param spaceId
     * @param picColor
     * @param loginUser
     * @return
     */
    @Override
    public List<PictureVO> searchPictureByColor(Long spaceId, String picColor, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(spaceId == null || StrUtil.isBlank(picColor), ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NO_AUTH_ERROR);
        // 2. 校验空间权限
        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        if (!loginUser.getId().equals(space.getUserId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "没有空间访问权限");
        }
        // 3. 查询该空间下所有图片（必须有主色调）
        List<Picture> pictureList = this.lambdaQuery()
                .eq(Picture::getSpaceId, spaceId)
                .isNotNull(Picture::getPicColor)
                .list();

        // 如果没有图片，直接返回空列表
        if (CollUtil.isEmpty(pictureList)) {
            return Collections.emptyList();
        }

        // 将目标颜色转为 Color 对象
        Color targetColor = Color.decode(picColor);

        // 4. 计算相似度并排序
        List<Picture> sortedPictures = pictureList.stream()
                .sorted(Comparator.comparingDouble(picture -> {
                    // 提取图片主色调
                    String hexColor = picture.getPicColor();
                    // 没有主色调的图片放到最后
                    if (StrUtil.isBlank(hexColor)) {
                        return Double.MAX_VALUE;
                    }
                    Color pictureColor = Color.decode(hexColor);
                    // 越大越相似，取负实现升序（相似度高排前面）
                    return -ColorSimilarUtils.calculateSimilarity(targetColor, pictureColor);
                }))
                // 取前 12 个
                .limit(12)
                .collect(Collectors.toList());

        // 转换为 PictureVO
        return sortedPictures.stream()
                .map(PictureVO::objToVo)
                .collect(Collectors.toList());
    }

    /**
     * 批量编辑图片分类和标签
     */
    @Override
    public void editPictureByBatch(PictureEditByBatchRequest pictureEditByBatchRequest, User loginUser) {
        //1.获取和校验参数
        List<Long> pictureIdList = pictureEditByBatchRequest.getPictureIdList();
        Long spaceId = pictureEditByBatchRequest.getSpaceId();
        String category = pictureEditByBatchRequest.getCategory();
        List<String> tags = pictureEditByBatchRequest.getTags();
        ThrowUtils.throwIf(CollUtil.isEmpty(pictureIdList), ErrorCode.PARAMS_ERROR, "图片ID列表不能为空");
        ThrowUtils.throwIf(spaceId == null, ErrorCode.PARAMS_ERROR, "空间ID不能为空");
        ThrowUtils.throwIf(loginUser==null, ErrorCode.NO_AUTH_ERROR, "用户未登录");
        //2.校验空间权限
        Space space=spaceService.getById(spaceId);
        ThrowUtils.throwIf(space==null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        if(!loginUser.getId().equals(space.getUserId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "没有空间访问权限");
        }
        //3.查询指定图片 仅选择需要的字段
        List<Picture> pictureList = this.lambdaQuery()
                .select(Picture::getId,Picture::getSpaceId)
                .eq(Picture::getSpaceId, spaceId)
                .in(Picture::getId, pictureIdList)
                .list();
        if(CollUtil.isEmpty(pictureList)) {
            return;
        }
        //4.更新分类和标签
        pictureList.forEach(picture->{
            if(StrUtil.isNotBlank(category)) {
                picture.setCategory(category);
            }
            if(CollUtil.isNotEmpty(tags)) {
                picture.setTags(JSONUtil.toJsonStr(tags));
            }
        });
        //批量重命名
        String nameRule = pictureEditByBatchRequest.getNameRule();
        fillPictureWithNameRule(pictureList, nameRule);
        //5.操作数据库进行批量更新
        boolean result = this.updateBatchById(pictureList);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "批量编辑图片失败");
    }

    /**
     * 根据命名规则批量重命名图片
     * @param pictureList
     * @param nameRule
     */
    private void fillPictureWithNameRule(List<Picture> pictureList, String nameRule) {
        if(StrUtil.isBlank(nameRule) || CollUtil.isEmpty(pictureList)) {
            return;
        }
        long count=1;
        try {
            for(Picture picture:pictureList) {
                String pictureName=nameRule.replaceAll("\\{序号}", String.valueOf(count++));
                picture.setName(pictureName);
            }
        } catch (Exception e) {
            log.error("名称解析错误", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "名称解析错误");
        }
    }


    /**
     * 创建扩图任务
     *
     * @return
     */
    @Override
    public CreateOutPaintingTaskResponse createOutPaintingTask(CreatePictureOutPaintingTaskRequest createPictureOutPaintingTaskRequest, User loginUser) {
        long pictureId=createPictureOutPaintingTaskRequest.getPictureId();
        Picture picture=Optional.ofNullable(this.getById(pictureId))
                .orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND_ERROR,"图片不存在"));
        //校验权限
        //checkPictureAuth(loginUser, picture);
        //创建扩图任务
        CreateOutPaintingTaskRequest createOutPaintingTaskRequest=new CreateOutPaintingTaskRequest();
        CreateOutPaintingTaskRequest.Input input=new CreateOutPaintingTaskRequest.Input();
        input.setImageUrl(picture.getUrl());
        createOutPaintingTaskRequest.setInput(input);
        createOutPaintingTaskRequest.setParameters(createPictureOutPaintingTaskRequest.getParameters());

        return aliYunAiApi.createOutPaintingTask(createOutPaintingTaskRequest);
    }
}




