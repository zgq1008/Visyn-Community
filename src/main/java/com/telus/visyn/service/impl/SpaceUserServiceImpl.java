package com.telus.visyn.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.manager.NotificationFactory;
import com.telus.visyn.model.dto.spaceuser.SpaceUserAddRequest;
import com.telus.visyn.model.dto.spaceuser.SpaceUserEditRequest;
import com.telus.visyn.model.dto.spaceuser.SpaceUserQueryRequest;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.SpaceUser;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.SpaceRoleEnum;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import com.telus.visyn.model.vo.SpaceUserVO;
import com.telus.visyn.model.vo.SpaceVO;
import com.telus.visyn.model.vo.UserVO;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.SpaceUserService;
import com.telus.visyn.mapper.SpaceUserMapper;
import com.telus.visyn.service.UserService;
import com.telus.visyn.service.UserNotificationService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
* @author ASUS
* @description 针对表【space_user(空间用户关联)】的数据库操作Service实现
* @createDate 2026-09-05 13:40:14
*/
@Service
public class SpaceUserServiceImpl extends ServiceImpl<SpaceUserMapper, SpaceUser>
    implements SpaceUserService{

    @Resource
    private UserService userService;
    @Resource
    private SpaceService spaceService;
    @Resource
    private UserNotificationService userNotificationService;
    @Resource
    private NotificationFactory notificationFactory;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long addSpaceUser(SpaceUserAddRequest spaceUserAddRequest, User operator) {
        ThrowUtils.throwIf(spaceUserAddRequest == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(operator == null, ErrorCode.NO_AUTH_ERROR);
        SpaceUser spaceUser = new SpaceUser();
        BeanUtils.copyProperties(spaceUserAddRequest, spaceUser);
        if (StrUtil.isBlank(spaceUser.getSpaceRole())) {
            spaceUser.setSpaceRole(SpaceRoleEnum.VIEWER.getValue());
        }
        validSpaceUser(spaceUser, true);

        Space space = spaceService.getById(spaceUser.getSpaceId());
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        ThrowUtils.throwIf(!Objects.equals(space.getSpaceType(), SpaceTypeEnum.TEAM.getValue()),
                ErrorCode.PARAMS_ERROR, "只能向团队空间添加成员");

        boolean result = this.save(spaceUser);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
        if (!Objects.equals(operator.getId(), spaceUser.getUserId())) {
            userNotificationService.createNotification(
                    notificationFactory.teamMemberAdded(space, spaceUser, operator));
        }
        return spaceUser.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSpaceUser(long spaceUserId, User operator) {
        ThrowUtils.throwIf(spaceUserId <= 0, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(operator == null, ErrorCode.NO_AUTH_ERROR);
        SpaceUser oldSpaceUser = this.getById(spaceUserId);
        ThrowUtils.throwIf(oldSpaceUser == null, ErrorCode.NOT_FOUND_ERROR, "空间成员不存在");
        Space space = spaceService.getById(oldSpaceUser.getSpaceId());
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");

        boolean removed = this.removeById(spaceUserId);
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR, "移除空间成员失败");
        if (!Objects.equals(operator.getId(), oldSpaceUser.getUserId())) {
            userNotificationService.createNotification(
                    notificationFactory.teamMemberRemoved(space, oldSpaceUser, operator));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editSpaceUser(SpaceUserEditRequest request, User operator) {
        ThrowUtils.throwIf(request == null || request.getId() == null || request.getId() <= 0,
                ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(operator == null, ErrorCode.NO_AUTH_ERROR);
        ThrowUtils.throwIf(StrUtil.isBlank(request.getSpaceRole()),
                ErrorCode.PARAMS_ERROR, "空间角色不能为空");

        SpaceUser updateSpaceUser = new SpaceUser();
        BeanUtils.copyProperties(request, updateSpaceUser);
        validSpaceUser(updateSpaceUser, false);

        SpaceUser oldSpaceUser = this.getById(request.getId());
        ThrowUtils.throwIf(oldSpaceUser == null, ErrorCode.NOT_FOUND_ERROR, "空间成员不存在");
        if (Objects.equals(oldSpaceUser.getSpaceRole(), request.getSpaceRole())) {
            return;
        }
        Space space = spaceService.getById(oldSpaceUser.getSpaceId());
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");

        Date changeTime = new Date();
        boolean updated = this.lambdaUpdate()
                .eq(SpaceUser::getId, oldSpaceUser.getId())
                .eq(SpaceUser::getSpaceRole, oldSpaceUser.getSpaceRole())
                .set(SpaceUser::getSpaceRole, request.getSpaceRole())
                .set(SpaceUser::getUpdateTime, changeTime)
                .update();
        ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "成员角色已被其他操作修改");

        if (!Objects.equals(operator.getId(), oldSpaceUser.getUserId())) {
            userNotificationService.createNotification(notificationFactory.teamRoleChanged(
                    space,
                    oldSpaceUser,
                    operator,
                    oldSpaceUser.getSpaceRole(),
                    request.getSpaceRole(),
                    changeTime));
        }
    }

    @Override
    public void validSpaceUser(SpaceUser spaceUser, boolean add) {
        ThrowUtils.throwIf(spaceUser == null, ErrorCode.PARAMS_ERROR);
        // 创建时，空间 id 和用户 id 必填
        Long spaceId = spaceUser.getSpaceId();
        Long userId = spaceUser.getUserId();
        if (add) {
            ThrowUtils.throwIf(ObjectUtil.hasEmpty(spaceId, userId), ErrorCode.PARAMS_ERROR);
            User user = userService.getById(userId);
            ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR, "用户不存在");
            Space space = spaceService.getById(spaceId);
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        }
        // 校验空间角色
        String spaceRole = spaceUser.getSpaceRole();
        SpaceRoleEnum spaceRoleEnum = SpaceRoleEnum.getEnumByValue(spaceRole);
        if (spaceRole != null && spaceRoleEnum == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间角色不存在");
        }
    }

    @Override
    public QueryWrapper<SpaceUser> getQueryWrapper(SpaceUserQueryRequest spaceUserQueryRequest) {
        QueryWrapper<SpaceUser> queryWrapper = new QueryWrapper<>();
        if (spaceUserQueryRequest == null) {
            return queryWrapper;
        }
        // 从对象中取值
        Long id = spaceUserQueryRequest.getId();
        Long spaceId = spaceUserQueryRequest.getSpaceId();
        Long userId = spaceUserQueryRequest.getUserId();
        String spaceRole = spaceUserQueryRequest.getSpaceRole();

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceId), "spaceId", spaceId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceRole), "spaceRole", spaceRole);
        return queryWrapper;
    }

    @Override
    public SpaceUserVO getSpaceUserVO(SpaceUser spaceUser, HttpServletRequest request) {
        // 对象转封装类
        SpaceUserVO spaceUserVO = SpaceUserVO.objToVo(spaceUser);
        // 关联查询用户信息
        Long userId = spaceUser.getUserId();
        if (userId != null && userId > 0) {
            User user = userService.getById(userId);
            UserVO userVO = userService.getUserVO(user);
            spaceUserVO.setUser(userVO);
        }
        // 关联查询空间信息
        Long spaceId = spaceUser.getSpaceId();
        if (spaceId != null && spaceId > 0) {
            Space space = spaceService.getById(spaceId);
            SpaceVO spaceVO = spaceService.getSpaceVO(space, request);
            spaceUserVO.setSpace(spaceVO);
        }
        return spaceUserVO;
    }

    @Override
    public List<SpaceUserVO> getSpaceUserVOList(List<SpaceUser> spaceUserList) {
        // 判断输入列表是否为空
        if (CollUtil.isEmpty(spaceUserList)) {
            return Collections.emptyList();
        }
        // 对象列表 => 封装对象列表
        List<SpaceUserVO> spaceUserVOList = spaceUserList.stream()
                .map(SpaceUserVO::objToVo)
                .collect(Collectors.toList());

        // 1. 收集需要查询的用户 ID 和空间 ID
        Set<Long> userIdSet = spaceUserList.stream()
                .map(SpaceUser::getUserId)
                .collect(Collectors.toSet());
        Set<Long> spaceIdSet = spaceUserList.stream()
                .map(SpaceUser::getSpaceId)
                .collect(Collectors.toSet());

        // 2. 批量查询用户和空间
        Map<Long, List<User>> userIdUserListMap = userService.listByIds(userIdSet).stream()
                .collect(Collectors.groupingBy(User::getId));
        Map<Long, List<Space>> spaceIdSpaceListMap = spaceService.listByIds(spaceIdSet).stream()
                .collect(Collectors.groupingBy(Space::getId));

        // 3. 填充 SpaceUserVO 的用户和空间信息
        spaceUserVOList.forEach(spaceUserVO -> {
            Long userId = spaceUserVO.getUserId();
            Long spaceId = spaceUserVO.getSpaceId();

            // 填充用户信息
            User user = null;
            if (userIdUserListMap.containsKey(userId)) {
                user = userIdUserListMap.get(userId).get(0);
            }
            spaceUserVO.setUser(userService.getUserVO(user));

            // 填充空间信息
            Space space = null;
            if (spaceIdSpaceListMap.containsKey(spaceId)) {
                space = spaceIdSpaceListMap.get(spaceId).get(0);
            }
            spaceUserVO.setSpace(SpaceVO.objToVo(space));
        });
        return spaceUserVOList;
    }
}




