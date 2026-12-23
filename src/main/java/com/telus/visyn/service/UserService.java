package com.telus.visyn.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.IService;
import com.telus.visyn.model.dto.user.UserQueryRequest;
import com.telus.visyn.model.dto.user.UserUpdateMyRequest;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.vo.LoginUserVO;
import com.telus.visyn.model.vo.UserVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
* @author ASUS
* @description 针对表【user(用户)】的数据库操作Service
* @createDate 2026-08-28 08:57:55
*/
public interface UserService extends IService<User> {

    /**
     * 用户注册
     * @param userAccount
     * @param userPassword
     * @param checkPassword
     * @return
     */
    long userRegister(String userAccount, String userPassword, String checkPassword);

    /**
     * 获取加密后的密码
     * @param userPassword
     * @return
     */
    String getEncryptedPassword(String userPassword);

    /**
     * 用户登录
     * @param userAccount
     * @param userPassword
     * @param request HttpServletRequest对象，用于获取客户端请求信息
     * @return
     */
    LoginUserVO userLogin(String userAccount, String userPassword, HttpServletRequest request);

    /**
     * 获得脱敏后的用户信息
     * @param user
     * @return
     */
    LoginUserVO getLoginUserVO(User user);

    /**
     * 获得脱敏后的用户信息列表
     * @param userList
     * @return
     */
    List<UserVO> getUserVOList(List<User> userList);

    /**
     * 获得脱敏后的用户信息
     * 返回给前端的用户信息，脱敏处理
     * @param user
     * @return
     */
    UserVO getUserVO(User user);


    /**
     * 获取当前的登录用户
     * 用于业务之间的调用，避免重复查询数据库
     */
    User getLoginUser(HttpServletRequest request);

    /**
     * 用户注销  退出登录
     * 判断request中的session是否有登录用户，如果有则注销
     */
    boolean userLogout(HttpServletRequest request);

    /**
     * 根据查询请求构建查询条件
     * @param userQueryRequest 用户查询请求对象
     * @return 查询条件封装的QueryWrapper对象
     */
    QueryWrapper<User> getQueryWrapper(UserQueryRequest userQueryRequest);

    /**
     * 判断当前用户是否时管理员
     */
    boolean isAdmin(User user);


    /**
     * 用户修改本人信息 用户名 头像 个人简介
     */
    boolean updateMyProfile(UserUpdateMyRequest dto, HttpServletRequest request);
}
