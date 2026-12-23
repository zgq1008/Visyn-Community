package com.telus.visyn.service.impl;


import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.telus.visyn.constant.UserConstant;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.manager.auth.StpKit;
import com.telus.visyn.manager.upload.AvatarUploadManager;
import com.telus.visyn.model.dto.user.UserQueryRequest;
import com.telus.visyn.model.dto.user.UserUpdateMyRequest;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.UserRoleEnum;
import com.telus.visyn.model.vo.LoginUserVO;
import com.telus.visyn.model.vo.UserVO;
import com.telus.visyn.service.UserService;
import com.telus.visyn.mapper.UserMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
* @author ASUS
* @description 针对表【user(用户)】的数据库操作Service实现
* @createDate 2026-08-28 08:57:55
*/
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService{


    @Resource
    private AvatarUploadManager avatarUploadManager;

    /**
     * 获取加密后的密码
     * @param userPassword
     * @return
     */
    public String getEncryptedPassword(String userPassword) {
        //加盐
        final String SALT = "telus";
        return DigestUtils.md5DigestAsHex((SALT+userPassword).getBytes());
    }

    @Override
    public long userRegister(String userAccount, String userPassword, String checkPassword) {
        //1. 校验参数
        if(StrUtil.hasBlank(userAccount, userPassword, checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if(userAccount.length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if(userPassword.length() < 8 || checkPassword.length() < 8) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码过短");
        }
        if(!userPassword.equals(checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "两次输入的密码不一致");
        }
        //2. 检查用户账号是否存在重复
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userAccount", userAccount);
        Long count = this.baseMapper.selectCount(queryWrapper);
        if (count >0){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号重复");
        }
        //3. 密码加密
        String encryptedPassword = getEncryptedPassword(userPassword);
        //4. 插入数据
        User user = new User();
        user.setUserAccount(userAccount);
        user.setUserPassword(encryptedPassword);
        user.setUserName("无名");
        user.setUserRole(UserRoleEnum.USER.getValue());
        boolean saveResult = this.save(user);
        if (!saveResult){
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "注册失败，数据库错误");
        }
        return user.getId();//id通过主键生成策略自动生成
    }


    @Override
    public LoginUserVO userLogin(String userAccount, String userPassword, HttpServletRequest request) {
        //1. 校验参数
        if(StrUtil.hasBlank(userAccount, userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if(userAccount.length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号错误");
        }
        if(userPassword.length() < 8 ) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码错误");
        }
        //2. 密码加密
        String encryptedPassword = getEncryptedPassword(userPassword);
        //3. 查询用户是否存在 创建查询对象
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userAccount", userAccount);
        queryWrapper.eq("userPassword", encryptedPassword);
        User user = this.baseMapper.selectOne(queryWrapper);
        if(user == null){
            log.info("user login failed, userAccount cannot match userPassword");
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在或密码错误");
        }
        //设置登录态
        request.getSession().setAttribute(UserConstant.USER_LOGIN_STATE, user.getId());
        //保存登录态到Sa-Token中 便于空间鉴权时使用
        StpKit.SPACE.login(user.getId());
        StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);
        return this.getLoginUserVO(user);
    }

    /**
     * 获得脱敏后的用户信息
     * @param user
     * @return
     */
    @Override
    public LoginUserVO getLoginUserVO(User user) {
        if(user==null){
            return null;
        }
        LoginUserVO loginUserVO = new LoginUserVO();
        BeanUtil.copyProperties(user, loginUserVO);
        return loginUserVO;
    }

    /**
     * 获得脱敏后的用户信息列表
     * @param userList
     * @return
     */
    @Override
    public List<UserVO> getUserVOList(List<User> userList) {
        if(CollUtil.isEmpty(userList)){
            return null;
        }
        return userList.stream()
                .map(this::getUserVO)
                .collect(Collectors.toList());
    }

    /**
     * 获得脱敏后的用户信息
     * 返回给前端的用户信息，脱敏处理
     * @param user
     * @return
     */
    @Override
    public UserVO getUserVO(User user) {
        if(user==null){
            return null;
        }
        UserVO userVO = new UserVO();
        BeanUtil.copyProperties(user, userVO);
        return userVO;
    }

    /**
     * 获取当前的登录用户
     * 用于业务之间的调用，不传递给前端 不需要脱敏
     * @param request
     * @return
     */
    @Override
    public User getLoginUser(HttpServletRequest request) {
        HttpSession session=request.getSession(false);//获取当前session，如果没有则返回null
        if(session==null){
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN,"用户未登录");
        }
        Object loginState=session.getAttribute(UserConstant.USER_LOGIN_STATE);//获取登录态
        if(!(loginState instanceof Long userId)){//判断登录态是否包含用户id
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN,"用户未登录");
        }
        User currentUser = this.getById(userId);
        if(currentUser==null){
            session.invalidate();//如果用户不存在，销毁session
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN,"用户未登录");
        }
        return currentUser;
    }

    @Override
    public boolean userLogout(HttpServletRequest request) {
        HttpSession session=request.getSession(false);//获取当前session，如果没有则返回null
        if(session==null){
            throw new BusinessException(ErrorCode.OPERATION_ERROR,"用户未登录");
        }
        StpKit.SPACE.logout();
        session.invalidate();//销毁session
        return true;
    }

    /**
     * 根据用户查询请求对象构建查询条件
     * @param userQueryRequest 用户查询请求对象
     * @return
     */
    @Override
    public QueryWrapper<User> getQueryWrapper(UserQueryRequest userQueryRequest) {
        if(userQueryRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数为空");
        }
        Long id = userQueryRequest.getId();
        String userName = userQueryRequest.getUserName();
        String userAccount = userQueryRequest.getUserAccount();
        String userProfile = userQueryRequest.getUserProfile();
        String userRole = userQueryRequest.getUserRole();
        int current = userQueryRequest.getCurrent();
        int pageSize = userQueryRequest.getPageSize();
        String sortField = userQueryRequest.getSortField();//排序字段
        String sortOrder = userQueryRequest.getSortOrder();//排序顺序
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq(ObjUtil.isNotNull(id), "id", id);
        queryWrapper.like(StrUtil.isNotBlank(userName), "userName", userName);
        queryWrapper.like(StrUtil.isNotBlank(userAccount), "userAccount", userAccount);
        queryWrapper.like(StrUtil.isNotBlank(userProfile), "userProfile", userProfile);
        queryWrapper.eq(StrUtil.isNotBlank(userRole), "userRole", userRole);
        //排序
        queryWrapper.orderBy(StrUtil.isNotEmpty(sortField), sortOrder.equals("ascend"), sortField);
        return queryWrapper;
    }

    @Override
    public boolean isAdmin(User user) {
        return user != null && UserRoleEnum.ADMIN.getValue().equals(user.getUserRole());
    }

    /**
     * 修改本人信息
     * @param dto
     * @param request
     * @return
     */
    @Override
    @Transactional(rollbackFor = Exception.class)//开启事务，保证数据一致性
    public boolean updateMyProfile(UserUpdateMyRequest dto, HttpServletRequest request) {
        //判断参数是否为空
        ThrowUtils.throwIf(dto == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        //判断传递的参数是否为空
        if(StrUtil.isBlank(dto.getUserName()) && StrUtil.isBlank(dto.getUserAvatar()) && StrUtil.isBlank(dto.getUserProfile())){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数为空");
        }
        //获取当前用户
        User loginUser=this.getLoginUser(request);

        //构造Mybatis-Plus的更新条件
        LambdaUpdateWrapper<User> wrapper = Wrappers.<User>lambdaUpdate()
                .eq(User::getId, loginUser.getId());
        if (dto.getUserName() != null) {
            String userName = dto.getUserName().trim();

            if (userName.isEmpty() || userName.length() > 256) {
                throw new BusinessException(
                        ErrorCode.PARAMS_ERROR, "用户名不能为空且不能超过 256 字符");
            }

            wrapper.set(User::getUserName, userName);
        }

        if (dto.getUserProfile() != null) {
            String userProfile = dto.getUserProfile().trim();//允许空字符串清空简介

            if (userProfile.length() > 512) {
                throw new BusinessException(
                        ErrorCode.PARAMS_ERROR, "简介不能超过 512 字符");
            }

            // 显式 set，允许空字符串清空简介。
            wrapper.set(User::getUserProfile, userProfile);
        }

        if (dto.getUserAvatar() != null) {
            String userAvatar = dto.getUserAvatar().trim();

            if (userAvatar.length() > 1024) {
                throw new BusinessException(
                        ErrorCode.PARAMS_ERROR, "头像地址过长");
            }

            // 未变化的历史头像保留，避免只改简介时被旧头像拦截。
            // 所有新头像地址均执行严格校验。
            if (!Objects.equals(userAvatar, loginUser.getUserAvatar())) {
                avatarUploadManager.validateAvatarUrl(
                        userAvatar, loginUser.getId());//校验头像地址是否合法
            }

            wrapper.set(User::getUserAvatar, userAvatar);
        }

        Date now = new Date();
        wrapper.set(User::getEditTime, now);
        wrapper.set(User::getUpdateTime, now);

        // SQL 只会更新上面明确指定的字段。
        boolean result = this.update(wrapper);
        if (!result) {
            throw new BusinessException(
                    ErrorCode.OPERATION_ERROR, "修改资料失败");
        }

        return true;
    }
}




