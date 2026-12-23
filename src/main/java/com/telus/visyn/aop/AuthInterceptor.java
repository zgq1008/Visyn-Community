package com.telus.visyn.aop;


import com.telus.visyn.annotation.AuthCheck;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.UserRoleEnum;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect//切面类
@Component
public class AuthInterceptor {

    @Resource
    private UserService userService;

    /**
     * 拦截带有@AuthCheck注解的方法
     * @return
     */
    @Around("@annotation(authCheck)")
    public Object doIntercept(ProceedingJoinPoint joinPoint, AuthCheck authCheck) throws Throwable {
        // 获取方法要求的角色
        String mustRole = authCheck.mustRole();
        // 获取当前请求的RequestAttributes对象
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = ((ServletRequestAttributes) requestAttributes).getRequest();
        // 获取当前登录用户
        User loginUser = userService.getLoginUser(request);
        // 将注解需要的角色字符串转换类型为枚举型
        UserRoleEnum mustRoleEnum = UserRoleEnum.getEnumValue(mustRole);
        //没有配置有效角色时直接放行
        if(mustRoleEnum == null) {
            return joinPoint.proceed();
        }
        //如果数据库中的角色值无法转换成枚举，则认为用户没有合法权限
        UserRoleEnum userRoleEnum = UserRoleEnum.getEnumValue(loginUser.getUserRole());
        if(userRoleEnum==null){
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        //要求必须有管理员权限 但是用户没有管理员权限 直接抛出异常
        if(UserRoleEnum.ADMIN.equals(mustRoleEnum)&&!UserRoleEnum.ADMIN.equals(userRoleEnum)){
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        //放行
        return joinPoint.proceed();
    }
}
