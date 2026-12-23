package com.telus.visyn.service.impl;


import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;

import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
// import com.telus.visyn.manager.sharding.DynamicShardingManager; // 分库分表已停用
import com.telus.visyn.mapper.SpaceMapper;
import com.telus.visyn.mapper.SpaceUserMapper;
import com.telus.visyn.model.dto.space.SpaceAddRequest;
import com.telus.visyn.model.dto.space.SpaceQueryRequest;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.SpaceUser;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.SpaceLevelEnum;
import com.telus.visyn.model.enums.SpaceRoleEnum;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import com.telus.visyn.model.vo.SpaceVO;
import com.telus.visyn.model.vo.UserVO;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.SpaceUserService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.stream.Collectors;

/**
* @author ASUS
* @description 针对表【space(空间)】的数据库操作Service实现
* @createDate 2026-09-01 08:48:13
*/
@Service
public class SpaceServiceImpl extends ServiceImpl<SpaceMapper, Space>
    implements SpaceService {

    @Resource
    private UserService userService;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private SpaceUserMapper spaceUserMapper;
//    @Autowired
//    private DynamicShardingManager dynamicShardingManager; // 分库分表已停用

    /**
     * 创建空间
     * @param spaceAddRequest
     * @param loginUser
     * @return
     */
    @Override
    public long addSpace(SpaceAddRequest spaceAddRequest, User loginUser){
        //1.填充参数默认值
        Space space = new Space();
        //对象拷贝
        BeanUtils.copyProperties(spaceAddRequest, space);
        if(StrUtil.isBlank(space.getSpaceName())){
            space.setSpaceName("默认空间");
        }
        if(space.getSpaceLevel() == null){
            space.setSpaceLevel(SpaceLevelEnum.COMMON.getValue());
        }
        if(space.getSpaceType()==null){
            space.setSpaceType(SpaceTypeEnum.PRIVATE.getValue());
        }
        this.fillSpaceBySpaceLevel(space);
        //2.校验参数
        this.validSpace(space, true);
        //3.校验权限
        Long userId = loginUser.getId();
        space.setUserId(userId);
        if(SpaceLevelEnum.COMMON.getValue()!= space.getSpaceLevel() && !userService.isAdmin(loginUser)){
            ThrowUtils.throwIf(true, ErrorCode.NO_AUTH_ERROR, "无权限创建该等级空间");
        }
        //4.控制一个用户只能创建一个私有空间以及一个团队空间 每个用户获取一把锁
        String lock=String.valueOf(userId).intern();//保证锁的唯一性
        synchronized (lock){
            Long newSpaceId= transactionTemplate.execute(status -> {
                //5.判断用户是否已经创建过空间
                boolean exists = this.lambdaQuery()
                        .eq(Space::getUserId, userId)
                        .eq(Space::getSpaceType,space.getSpaceType())//查询同类型空间
                        .exists();
                ThrowUtils.throwIf(exists, ErrorCode.PARAMS_ERROR, "每个用户每类空间只能创建一个");
                //6.插入数据
                boolean result = this.save(space);
                ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "创建空间失败");
                //创建成功后 如果说是团队空间 关联新增团队成员记录
                if(space.getSpaceType()==SpaceTypeEnum.TEAM.getValue()){
                    SpaceUser spaceUser=new SpaceUser();
                    spaceUser.setSpaceId(space.getId());
                    spaceUser.setUserId(userId);
                    spaceUser.setSpaceRole(SpaceRoleEnum.ADMIN.getValue());
                    /**
                     * 调用SpaceUserService会产生Bean循环依赖问题，直接调用Mapper插入数据
                     */
                    int insertedRows = spaceUserMapper.insert(spaceUser);
                    ThrowUtils.throwIf(
                            insertedRows != 1,
                            ErrorCode.OPERATION_ERROR,
                            "创建团队成员记录失败"
                    );
                }
                // 创建分表逻辑已停用，所有图片直接写入 picture 表；保留代码便于恢复
//                dynamicShardingManager.createSpacePictureTable(space);
                return space.getId();
            });
            return Optional.ofNullable(newSpaceId).orElse(-1L);
        }
    }

    /**
     * 校验空间数据
     * @param space
     * @param add
     */
    @Override
    public void validSpace(Space space, boolean add) {
        //space判空
        ThrowUtils.throwIf(space == null, ErrorCode.PARAMS_ERROR);
        //取值
        String spaceName = space.getSpaceName();
        Integer spaceLevel = space.getSpaceLevel();
        SpaceLevelEnum spaceLevelEnum = SpaceLevelEnum.getEnumByValue(spaceLevel);
        Integer spaceType = space.getSpaceType();
        SpaceTypeEnum spaceTypeEnum = SpaceTypeEnum.getEnumByValue(spaceType);
        //如果是创建空间
        if(add){
            //spaceName不能为空
            ThrowUtils.throwIf(spaceName == null || spaceName.isEmpty(), ErrorCode.PARAMS_ERROR, "空间名称不能为空");
            //spaceLevel不能为空
            ThrowUtils.throwIf(spaceLevel == null, ErrorCode.PARAMS_ERROR, "空间等级不能为空");
            ThrowUtils.throwIf(spaceType==null,ErrorCode.PARAMS_ERROR,"空间类别不能为空");
        }
        //修改数据时 如果要修改空间级别
        if(spaceLevel !=null && spaceLevelEnum == null){
            ThrowUtils.throwIf(true, ErrorCode.PARAMS_ERROR, "空间等级不存在");
        }
        if(StrUtil.isNotBlank(spaceName) && spaceName.length() > 30){
            ThrowUtils.throwIf(true, ErrorCode.PARAMS_ERROR, "空间名称过长");
        }
        if( spaceType != null && spaceTypeEnum == null){
            ThrowUtils.throwIf(true, ErrorCode.PARAMS_ERROR, "空间类别不存在");
        }
    }

    /**
     * 获取空间封装类
     */
    @Override
    public SpaceVO getSpaceVO(Space space, HttpServletRequest request) {
        // 对象转封装类
        SpaceVO spaceVO = SpaceVO.objToVo(space);
        // 关联查询用户信息
        Long userId = space.getUserId();
        if (userId != null && userId > 0) {
            User user = userService.getById(userId);
            UserVO userVO = userService.getUserVO(user);
            spaceVO.setUser(userVO);
        }
        return spaceVO;
    }

    /**
     * 分页获取空间封装
     */
    @Override
    public Page<SpaceVO> getSpaceVOPage(Page<Space> spacePage, HttpServletRequest request) {
        //将分页中的记录取出 转换成VO对象
        List<Space> spaceList = spacePage.getRecords();
        Page<SpaceVO> spaceVOPage = new Page<>(spacePage.getCurrent(), spacePage.getSize(), spacePage.getTotal());
        if (CollUtil.isEmpty(spaceList)) {
            return spaceVOPage;
        }
        // 对象列表 => 封装对象列表
        List<SpaceVO> spaceVOList = spaceList.stream()
                .map(SpaceVO::objToVo)
                .collect(Collectors.toList());

        // 1. 关联查询用户信息
        Set<Long> userIdSet = spaceList.stream()
                .map(Space::getUserId)
                .collect(Collectors.toSet());
        Map<Long, List<User>> userIdUserListMap = userService.listByIds(userIdSet).stream()
                .collect(Collectors.groupingBy(User::getId));

        // 2. 填充信息
        spaceVOList.forEach(spaceVO -> {
            Long userId = spaceVO.getUserId();
            User user = null;
            if (userIdUserListMap.containsKey(userId)) {
                user = userIdUserListMap.get(userId).get(0);
            }
            spaceVO.setUser(userService.getUserVO(user));
        });

        spaceVOPage.setRecords(spaceVOList);
        return spaceVOPage;
    }

    /**
     * 获取查询条件封装类
     * @param spaceQueryRequest
     * @return
     */
    @Override
    public QueryWrapper<Space> getQueryWrapper(SpaceQueryRequest spaceQueryRequest) {
        QueryWrapper<Space> queryWrapper = new QueryWrapper<>();
        if (spaceQueryRequest == null) {
            return queryWrapper;
        }
        // 从对象中取值
        Long id = spaceQueryRequest.getId();
        Long userId = spaceQueryRequest.getUserId();
        String spaceName = spaceQueryRequest.getSpaceName();
        Integer spaceLevel = spaceQueryRequest.getSpaceLevel();
        Integer spaceType = spaceQueryRequest.getSpaceType();
        String sortField = spaceQueryRequest.getSortField();
        String sortOrder = spaceQueryRequest.getSortOrder();

        // 从多字段中搜索
        queryWrapper.eq(ObjUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.like(StrUtil.isNotBlank(spaceName), "spaceName", spaceName);
        queryWrapper.eq(ObjUtil.isNotEmpty(spaceLevel), "spaceLevel", spaceLevel);
        queryWrapper.eq(ObjUtil.isNotEmpty(spaceType), "spaceType", spaceType);

        // 排序
        queryWrapper.orderBy(StrUtil.isNotEmpty(sortField), sortOrder.equals("ascend"), sortField);
        return queryWrapper;
    }

    /**
     * 根据空间级别，自动填充限额
     * @param space
     */
    @Override
    public void fillSpaceBySpaceLevel(Space space) {
        // 根据空间级别，自动填充限额
        SpaceLevelEnum spaceLevelEnum = SpaceLevelEnum.getEnumByValue(space.getSpaceLevel());
        if (spaceLevelEnum != null) {
            long maxSize = spaceLevelEnum.getMaxSize();
            // 只有管理员没有设置最大值时 才会自动填充
            if (space.getMaxSize() == null) {
                space.setMaxSize(maxSize);
            }
            long maxCount = spaceLevelEnum.getMaxCount();
            if (space.getMaxCount() == null) {
                space.setMaxCount(maxCount);
            }
        }
    }

    /**
     * 校验空间权限
     * @param loginUser
     * @param space
     */
    @Override
    public void checkSpaceAuth(User loginUser, Space space) {
        // 仅本人或管理员可删除
        if (!space.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
    }
}




