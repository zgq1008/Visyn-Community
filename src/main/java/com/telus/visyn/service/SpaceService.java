package com.telus.visyn.service;


import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.telus.visyn.model.dto.space.SpaceAddRequest;
import com.telus.visyn.model.dto.space.SpaceQueryRequest;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.vo.SpaceVO;
import jakarta.servlet.http.HttpServletRequest;


/**
* @author ASUS
* @description 针对表【space(空间)】的数据库操作Service
* @createDate 2026-09-01 08:48:13
*/
public interface SpaceService extends IService<Space> {

    /**
     * 创建空间
     * @param spaceAddRequest
     * @param loginUser
     * @return
     */
    long addSpace(SpaceAddRequest spaceAddRequest, User loginUser);

    /**
     * 校验空间数据
     */
    public void validSpace(Space space,boolean add);

    /**
     * 获取空间视图对象
     */
    SpaceVO getSpaceVO(Space space, HttpServletRequest request);

    /**
     * 获取空间视图对象分页
     */
    Page<SpaceVO> getSpaceVOPage(Page<Space> spacePage, HttpServletRequest request);

    /**
     * 获取查询包装器
     * @param spaceQueryRequest
     * @return
     */
    QueryWrapper<Space> getQueryWrapper(SpaceQueryRequest spaceQueryRequest);

    /**
     * 根据空间级别，自动填充限额
     */
    void fillSpaceBySpaceLevel(Space space);

    /**
     * 校验空间权限
     */
    void checkSpaceAuth(User loginUser, Space space);
}
