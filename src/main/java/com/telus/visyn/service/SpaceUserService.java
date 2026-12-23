package com.telus.visyn.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.IService;
import com.telus.visyn.model.dto.spaceuser.SpaceUserAddRequest;
import com.telus.visyn.model.dto.spaceuser.SpaceUserEditRequest;
import com.telus.visyn.model.dto.spaceuser.SpaceUserQueryRequest;
import com.telus.visyn.model.entity.SpaceUser;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.vo.SpaceUserVO;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;


/**
* @author ASUS
* @description 针对表【space_user(空间用户关联)】的数据库操作Service
* @createDate 2026-09-05 13:40:14
*/
public interface SpaceUserService extends IService<SpaceUser> {

    /**
     * 添加空间成员
     */
    long addSpaceUser(SpaceUserAddRequest spaceUserAddRequest, User operator);

    /**
     * 从空间移除成员并通知被移除用户。
     */
    void deleteSpaceUser(long spaceUserId, User operator);

    /**
     * 修改成员角色，并在角色实际变化时发送通知。
     */
    void editSpaceUser(SpaceUserEditRequest spaceUserEditRequest, User operator);

    /**
     * 校验空间成员对象
     */
    void validSpaceUser(SpaceUser spaceUser, boolean add);

    /**
     * 将查询请求对象转换为Mybatis Plus的查询条件对象
     */
    QueryWrapper<SpaceUser> getQueryWrapper(SpaceUserQueryRequest spaceUserQueryRequest);

    /**
     * 查询单个封装类
     */
    SpaceUserVO getSpaceUserVO(SpaceUser spaceUser, HttpServletRequest request);

    /**
     * 查询封装列表
     */
    List<SpaceUserVO> getSpaceUserVOList(List<SpaceUser> spaceUserList);
}
