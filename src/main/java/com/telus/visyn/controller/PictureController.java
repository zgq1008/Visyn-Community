package com.telus.visyn.controller;


import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.telus.visyn.annotation.AuthCheck;
import com.telus.visyn.api.aliyunai.AliYunAiApi;
import com.telus.visyn.api.aliyunai.model.CreateOutPaintingTaskResponse;
import com.telus.visyn.api.aliyunai.model.GetOutPaintingTaskResponse;
import com.telus.visyn.common.BaseResponse;
import com.telus.visyn.common.DeleteRequest;
import com.telus.visyn.common.ResultUtils;
import com.telus.visyn.constant.UserConstant;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.manager.PictureListCacheManager;
import com.telus.visyn.manager.auth.SpaceUserAuthManager;
import com.telus.visyn.manager.auth.StpKit;
import com.telus.visyn.manager.auth.annotation.SaSpaceCheckPermission;
import com.telus.visyn.manager.auth.model.SpaceUserPermissionConstant;
import com.telus.visyn.model.dto.picture.*;
import com.telus.visyn.model.dto.space.SpaceLevel;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.PictureReviewStatusEnum;
import com.telus.visyn.model.enums.SpaceLevelEnum;
import com.telus.visyn.model.vo.PictureTagCategory;
import com.telus.visyn.model.vo.PictureVO;
import com.telus.visyn.service.PictureService;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.Operation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@RestController//转换为json格式
@RequestMapping("/picture")
@Slf4j
public class PictureController {

        @Resource
        private PictureService pictureService;
        @Resource
        private UserService userService;
        @Resource
        private PictureListCacheManager pictureListCacheManager;


        @Autowired
        private SpaceService spaceService;
        @Resource
        private AliYunAiApi aliYunAiApi;
    @Autowired
    private SpaceUserAuthManager spaceUserAuthManager;

    /**
         * 上传图片（可重新上传）
         */
        @PostMapping("/upload")
        //@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
        @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_UPLOAD)
        public BaseResponse<PictureVO> uploadPicture(
                @RequestPart("file") MultipartFile multipartFile,
                @ModelAttribute PictureUploadRequest pictureUploadRequest,
                HttpServletRequest request) {
            User loginUser = userService.getLoginUser(request);//从Request中获取当前登录用户
            PictureVO pictureVO = pictureService.uploadPicture(multipartFile, pictureUploadRequest, loginUser);
            pictureListCacheManager.invalidateAll();
            return ResultUtils.success(pictureVO);
        }


        /**
         * 通过Url上传图片（可重新上传）
         */
        @PostMapping(path = "/upload/url",
        consumes = MediaType.APPLICATION_JSON_VALUE)
        @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_UPLOAD)
        public BaseResponse<PictureVO> uploadPictureByUrl(@RequestBody PictureUploadRequest pictureUploadRequest, HttpServletRequest request) {
            User loginUser = userService.getLoginUser(request);
            PictureVO pictureVO = pictureService.uploadPicture(pictureUploadRequest.getFileUrl(), pictureUploadRequest, loginUser);
            pictureListCacheManager.invalidateAll();
            return ResultUtils.success(pictureVO);
        }

         /**
         * 删除图片
         */
        @PostMapping("/delete")
        @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_DELETE)
        public BaseResponse<Boolean> deletePicture(@RequestBody DeleteRequest deleteRequest, HttpServletRequest request) {
            if (deleteRequest == null || deleteRequest.getId() <= 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR);
            }
            User loginUser = userService.getLoginUser(request);
            pictureService.deletePicture(deleteRequest.getId(), loginUser);
            return ResultUtils.success(true);
        }

        /**
         * 更新图片（仅管理员可用）
         */
        @PostMapping("/update")
        @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
        public BaseResponse<Boolean> updatePicture(@RequestBody PictureUpdateRequest pictureUpdateRequest,
                                                   HttpServletRequest request) {
            User loginUser = userService.getLoginUser(request);
            if (pictureUpdateRequest == null || pictureUpdateRequest.getId() <= 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR);
            }
            // 将DTO转为实体
            Picture picture = new Picture();
            BeanUtils.copyProperties(pictureUpdateRequest, picture);
            // list tags 转为 json字符串
            picture.setTags(JSONUtil.toJsonStr(pictureUpdateRequest.getTags()));
            // 数据校验
            pictureService.validPicture(picture);
            // 判断是否存在
            long id = pictureUpdateRequest.getId();
            Picture oldPicture = pictureService.getById(id);
            ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR);
            //补充审核参数
            pictureService.fileReviewParams(picture,loginUser);
            // 操作数据库
            boolean result = pictureService.updateById(picture);
            ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
            pictureListCacheManager.invalidateAll();
            return ResultUtils.success(true);
        }

        /**
         * 根据 id 获取图片（仅管理员可用，返回原始实体）
         */
        @GetMapping("/get")
        @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
        public BaseResponse<Picture> getPictureById(long id, HttpServletRequest request) {
            ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
            // 查询数据库
            Picture picture = pictureService.getById(id);
            ThrowUtils.throwIf(picture == null, ErrorCode.NOT_FOUND_ERROR);
            return ResultUtils.success(picture);
        }

        /**
         * 根据 id 获取图片（封装VO，对外接口）
         */
        @GetMapping("/get/vo")
        public BaseResponse<PictureVO> getPictureVOById(long id, HttpServletRequest request) {
            ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
            // 查询数据库
            Picture picture = pictureService.getById(id);
            ThrowUtils.throwIf(picture == null, ErrorCode.NOT_FOUND_ERROR);

            //空间权限校验
            Long spaceId = picture.getSpaceId();
            Space space = null;
            if(spaceId != null){
                boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.PICTURE_VIEW);
                ThrowUtils.throwIf(!hasPermission, ErrorCode.NO_AUTH_ERROR);

                //已经修改为使用注解鉴权
                //pictureService.checkPictureAuth(loginUser, picture);
                space = spaceService.getById(spaceId);
                ThrowUtils.throwIf(space==null, ErrorCode.NOT_FOUND_ERROR,"空间不存在");

            }
            User loginUser = userService.getLoginUser(request);
            List<String> permissionList = spaceUserAuthManager.getPermissionList(space, loginUser);
            PictureVO pictureVO = pictureService.getPictureVO(picture, request);
            pictureVO.setPermissionList(permissionList);
            // 获取封装类
            return ResultUtils.success(pictureVO);
        }

        /**
         * 分页获取图片列表（仅管理员，返回原始实体）
         */
        @PostMapping("/list/page")
        @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
        public BaseResponse<Page<Picture>> listPictureByPage(@RequestBody PictureQueryRequest pictureQueryRequest) {
            long current = pictureQueryRequest.getCurrent();
            long size = pictureQueryRequest.getPageSize();
            // 查询数据库
            Page<Picture> picturePage = pictureService.page(new Page<>(current, size),
                    pictureService.getQueryWrapper(pictureQueryRequest));
            return ResultUtils.success(picturePage);
        }

        /**
         * 分页获取图片列表（封装VO，对外接口）
         * 针对普通用户
         */
        @PostMapping("/list/page/vo")
        public BaseResponse<Page<PictureVO>> listPictureVOByPage(@RequestBody PictureQueryRequest pictureQueryRequest,
                                                                 HttpServletRequest request) {
            long current = pictureQueryRequest.getCurrent();
            long size = pictureQueryRequest.getPageSize();
            // 限制爬虫，每页最多20条
            ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
            //空间权限校验
            Long spaceId = pictureQueryRequest.getSpaceId();
            if(spaceId==null){
                //普通用户默认只查询审核通过的图片
                pictureQueryRequest.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
                pictureQueryRequest.setNullSpaceId(true);//如果没有指定空间id，则只查询未分配空间的图片
            }else{
                boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.PICTURE_VIEW);
                ThrowUtils.throwIf(!hasPermission, ErrorCode.NO_AUTH_ERROR);
                //如果指定了空间id，则需要校验空间权限
//                User loginUser = userService.getLoginUser(request);
//                Space space = spaceService.getById(spaceId);//校验空间是否存在
//                ThrowUtils.throwIf(space==null, ErrorCode.NOT_FOUND_ERROR,"空间不存在");
//                //校验空间权限
//                if(!loginUser.getId().equals(space.getUserId())){
//                    //如果不是空间的创建者，则需要校验空间是否公开
//                      throw new BusinessException(ErrorCode.NO_AUTH_ERROR,"没有权限访问该空间");
//                }
            }
            // 查询数据库
            Page<Picture> picturePage = pictureService.page(new Page<>(current, size),
                    pictureService.getQueryWrapper(pictureQueryRequest));
            // 获取封装类VO
            return ResultUtils.success(pictureService.getPictureVOPage(picturePage, request));
        }

        /**
         * 分页获取图片列表（封装VO，对外接口）
         * 针对普通用户，使用Redis缓存
         */
        @Deprecated
        @PostMapping("/list/page/vo/cache/redis")
        public BaseResponse<Page<PictureVO>> listPictureVOByPageWithLocalCache(@RequestBody PictureQueryRequest pictureQueryRequest,
                                                                          HttpServletRequest request) {
            long current = pictureQueryRequest.getCurrent();
            long size = pictureQueryRequest.getPageSize();
            // 限制爬虫，每页最多20条
            ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
            //普通用户默认只查询审核通过的图片
            pictureQueryRequest.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
            String redisKey = pictureListCacheManager.buildCacheKey(pictureQueryRequest);
            String cachedValue = pictureListCacheManager.getRedis(redisKey);
            if(cachedValue!=null){
                //缓存命中，直接返回
                Page<PictureVO> pictureVOPage = JSONUtil.toBean(cachedValue, Page.class);//将缓存的json字符串转为Page<PictureVO>对象
                return ResultUtils.success(pictureVOPage);
            }
            // 查询数据库
            Page<Picture> picturePage = pictureService.page(new Page<>(current, size),
                    pictureService.getQueryWrapper(pictureQueryRequest));
            Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage, request);
            //将查询结果缓存到Redis中，设置过期时间为5分钟
            String cacheValue = JSONUtil.toJsonStr(pictureVOPage);//将Page<PictureVO>对象转为json字符串
            pictureListCacheManager.putRedis(redisKey, cacheValue);
            // 获取封装类VO
            return ResultUtils.success(pictureVOPage);
        }

        /**
         * 分页获取图片列表（封装VO，对外接口）
         * 针对普通用户，使用本地缓存Caffeine
         */
        @Deprecated
        @PostMapping("/list/page/vo/cache/local")
        public BaseResponse<Page<PictureVO>> listPictureVOByPageWithRedisCache(@RequestBody PictureQueryRequest pictureQueryRequest,
                                                                          HttpServletRequest request) {
            long current = pictureQueryRequest.getCurrent();
            long size = pictureQueryRequest.getPageSize();
            // 限制爬虫，每页最多20条
            ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
            //普通用户默认只查询审核通过的图片
            pictureQueryRequest.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
            String redisKey = pictureListCacheManager.buildCacheKey(pictureQueryRequest);
            String cachedValue = pictureListCacheManager.getLocal(redisKey);
            if(cachedValue!=null){
                //缓存命中，直接返回
                Page<PictureVO> pictureVOPage = JSONUtil.toBean(cachedValue, Page.class);//将缓存的json字符串转为Page<PictureVO>对象
                return ResultUtils.success(pictureVOPage);
            }
            // 查询数据库
            Page<Picture> picturePage = pictureService.page(new Page<>(current, size),
                    pictureService.getQueryWrapper(pictureQueryRequest));
            Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage, request);
            //将查询结果缓存到本地缓存中
            String cacheValue = JSONUtil.toJsonStr(pictureVOPage);//将Page<PictureVO>对象转为json字符串
            pictureListCacheManager.putLocal(redisKey, cacheValue);
            // 获取封装类VO
            return ResultUtils.success(pictureVOPage);
        }

        /**
         * 多级缓存
         * 先查询本地缓存Caffeine，如果没有命中，再查询Redis缓存，如果Redis也没有命中，再查询数据库
         * 适用于高并发场景，减少数据库压力
         */
        @Deprecated
        @PostMapping("/list/page/vo/cache")
        public BaseResponse<Page<PictureVO>> listPictureVOByPageWithCache(@RequestBody PictureQueryRequest pictureQueryRequest,
                                                                          HttpServletRequest request) {
            long current = pictureQueryRequest.getCurrent();
            long size = pictureQueryRequest.getPageSize();
            // 限制爬虫，每页最多20条
            ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
            //普通用户默认只查询审核通过的图片
            pictureQueryRequest.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
            String redisKey = pictureListCacheManager.buildCacheKey(pictureQueryRequest);
            //1.先查询本地缓存Caffeine
            String cachedValue = pictureListCacheManager.getLocal(redisKey);
            if(cachedValue!=null){
                //缓存命中，直接返回
                Page<PictureVO> pictureVOPage = JSONUtil.toBean(cachedValue, Page.class);//将缓存的json字符串转为Page<PictureVO>对象
                return ResultUtils.success(pictureVOPage);
            }
            //2.再查询Redis缓存
            cachedValue = pictureListCacheManager.getRedis(redisKey);
            if(cachedValue!=null){
                //缓存命中，直接返回
                Page<PictureVO> pictureVOPage = JSONUtil.toBean(cachedValue, Page.class);//将缓存的json字符串转为Page<PictureVO>对象
                //将查询结果缓存到本地缓存中
                pictureListCacheManager.putLocal(redisKey, cachedValue);
                return ResultUtils.success(pictureVOPage);
            }
            //3. 最后查询数据库
            Page<Picture> picturePage = pictureService.page(new Page<>(current, size),
                    pictureService.getQueryWrapper(pictureQueryRequest));
            Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage, request);
            //将查询结果缓存到本地缓存中
            String cacheValue = JSONUtil.toJsonStr(pictureVOPage);//将Page<PictureVO>对象转为json字符串
            pictureListCacheManager.putLocal(redisKey, cacheValue);
            pictureListCacheManager.putRedis(redisKey, cacheValue);
            // 获取封装类VO
            return ResultUtils.success(pictureVOPage);
        }


        /**
         * 编辑图片（给普通用户使用）
         */
        @PostMapping("/edit")
        @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_EDIT)
        public BaseResponse<Boolean> editPicture(@RequestBody PictureEditRequest pictureEditRequest, HttpServletRequest request) {
            if (pictureEditRequest == null || pictureEditRequest.getId() <= 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR);
            }
            User loginUser = userService.getLoginUser(request);
            pictureService.editPicture(pictureEditRequest, loginUser);
            pictureListCacheManager.invalidateAll();//清除缓存
            return ResultUtils.success(true);
        }

    /**
     * 获取预设标签和分类列表
     */
    @GetMapping("/tag_category")
    public BaseResponse<PictureTagCategory> listPictureTagCategory() {
        PictureTagCategory pictureTagCategory = new PictureTagCategory();
        List<String> tagList = Arrays.asList("热门", "搞笑", "生活", "高清", "艺术", "校园", "背景", "简历", "创意");
        List<String> categoryList = Arrays.asList("模板", "电商", "表情包", "素材", "海报");
        pictureTagCategory.setTagList(tagList);
        pictureTagCategory.setCategoryList(categoryList);
        return ResultUtils.success(pictureTagCategory);
    }

    /**
     * 图片审核（仅管理员可用）
     * @param pictureReviewRequest
     * @param request
     * @return
     */
    @PostMapping("/review")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> doPictureReview(@RequestBody PictureReviewRequest pictureReviewRequest,
                                                       HttpServletRequest request) {
       ThrowUtils.throwIf(pictureReviewRequest == null, ErrorCode.PARAMS_ERROR);
       User loginUser = userService.getLoginUser(request);
       pictureService.doPictureReview(pictureReviewRequest, loginUser);
       pictureListCacheManager.invalidateAll();
       return ResultUtils.success(true);
    }

    /**
     * 批量抓取图片（仅管理员可用）
     */
    @PostMapping("/upload/batch")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @Operation(summary = "批量抓取并创建图片（仅管理员）")
    public BaseResponse<PictureUploadBatchResult> uploadPictureByBatch(
            @RequestBody PictureUploadByBatchRequest pictureUploadByBatchRequest,
            HttpServletRequest request
    ) {
        ThrowUtils.throwIf(pictureUploadByBatchRequest == null, ErrorCode.PARAMS_ERROR);
        User loginUser = userService.getLoginUser(request);
        PictureUploadBatchResult result = pictureService.uploadPictureByBatch(pictureUploadByBatchRequest, loginUser);
        if (result.getCreatedCount() > 0) {
            pictureListCacheManager.invalidateAll();
        }
        return ResultUtils.success(result);
    }

    /**
     * 手动使图片列表缓存失效。
     * 用于管理员绕过后端直接修改数据库后同步缓存版本。
     */
    @PostMapping("/cache/clear")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @Operation(summary = "清除图片列表缓存（仅管理员）")
    public BaseResponse<Boolean> clearPictureListCache() {
        boolean success = pictureListCacheManager.invalidateAll();
        ThrowUtils.throwIf(!success, ErrorCode.SYSTEM_ERROR, "图片列表缓存清除失败");
        return ResultUtils.success(true);
    }

    /**
     * 获取空间等级列表
     */
    @GetMapping("/list/level")
    public BaseResponse<List<SpaceLevel>> listSpaceLevel() {
        List<SpaceLevel> spaceLevelList = Arrays.stream(SpaceLevelEnum.values()) // 获取所有枚举
                .map(spaceLevelEnum -> new SpaceLevel(
                        spaceLevelEnum.getValue(),
                        spaceLevelEnum.getText(),
                        spaceLevelEnum.getMaxCount(),
                        spaceLevelEnum.getMaxSize()))
                .collect(Collectors.toList());
        return ResultUtils.success(spaceLevelList);
    }

    /**
     * 根据颜色搜索图片
     * @param searchPictureByColorRequest
     * @return
     */
    @PostMapping("/search/color")
    @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_VIEW)
    public BaseResponse<List<PictureVO>> searchPictureByColor(@RequestBody SearchPictureByColorRequest searchPictureByColorRequest, HttpServletRequest request) {
        ThrowUtils.throwIf(searchPictureByColorRequest == null, ErrorCode.PARAMS_ERROR);
        String picColor = searchPictureByColorRequest.getPicColor();
        Long spaceId = searchPictureByColorRequest.getSpaceId();
        User loginUser = userService.getLoginUser(request);
        List<PictureVO> result = pictureService.searchPictureByColor(spaceId, picColor, loginUser);
        return ResultUtils.success(result);
    }

    /**
     * 批量编辑个人空间图片的标签和分类
     */
    @PostMapping("/edit/batch")
    @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_EDIT)
    public BaseResponse<Boolean> editPictureByBatch(@RequestBody PictureEditByBatchRequest pictureEditByBatchRequest, HttpServletRequest request) {
        ThrowUtils.throwIf(pictureEditByBatchRequest == null, ErrorCode.PARAMS_ERROR);
        User loginUser = userService.getLoginUser(request);
        pictureService.editPictureByBatch(pictureEditByBatchRequest, loginUser);
        pictureListCacheManager.invalidateAll();//清除缓存
        return ResultUtils.success(true);
    }

    /**
     * 创建AI扩图任务
     */
    @PostMapping("/out_painting/create_task")
    @SaSpaceCheckPermission(value= SpaceUserPermissionConstant.PICTURE_EDIT)
    public BaseResponse<CreateOutPaintingTaskResponse> createPictureOutPaintingTask(
            @RequestBody CreatePictureOutPaintingTaskRequest createPictureOutPaintingTaskRequest,
            HttpServletRequest request) {
        if (createPictureOutPaintingTaskRequest == null || createPictureOutPaintingTaskRequest.getPictureId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        CreateOutPaintingTaskResponse response = pictureService.createOutPaintingTask(createPictureOutPaintingTaskRequest, loginUser);
        return ResultUtils.success(response);
    }

    /**
     * 查询 AI 扩图任务
     */
    @GetMapping("/out_painting/get_task")
    public BaseResponse<GetOutPaintingTaskResponse> getPictureOutPaintingTask(String taskId) {
        ThrowUtils.throwIf(StrUtil.isBlank(taskId), ErrorCode.PARAMS_ERROR);
        GetOutPaintingTaskResponse task = aliYunAiApi.getOutPaintingTask(taskId);
        return ResultUtils.success(task);
    }

}

