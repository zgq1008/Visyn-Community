package com.telus.visyn.manager.auth.annotation;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.strategy.SaAnnotationStrategy;
import com.telus.visyn.constant.UserConstant;
import com.telus.visyn.manager.auth.StpKit;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 配置类
 * 开启注解和配置
 */
@Configuration
public class SaTokenConfigure implements WebMvcConfigurer {

    // 注册 Sa‑Token 拦截器，打开注解式鉴权功能
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // HTTP Session 是项目的主登录态。每次请求先同步空间登录态，避免后端重启后
        // HTTP Session 仍有效、Sa-Token 内存登录态已丢失而导致空间接口误报 403。
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                HttpSession session = request.getSession(false);
                if (session != null) {
                    Object loginState = session.getAttribute(UserConstant.USER_LOGIN_STATE);
                    if (loginState instanceof Long userId) {
                        Object spaceLoginId = StpKit.SPACE.getLoginIdDefaultNull();
                        if (spaceLoginId == null || !userId.toString().equals(spaceLoginId.toString())) {
                            StpKit.SPACE.login(userId);
                        }
                    }
                }
                return true;
            }
        }).addPathPatterns("/**").order(-101);

        // 注册 Sa‑Token 拦截器，打开注解式鉴权功能
        registry.addInterceptor(new SaInterceptor()).addPathPatterns("/**").order(-100);
    }

    @PostConstruct
    public void rewriteSaStrategy() {
        // 重写Sa‑Token的注解处理器，增加注解合并功能
        SaAnnotationStrategy.instance.getAnnotation = (element, annotationClass) -> {
            return AnnotatedElementUtils.getMergedAnnotation(element, annotationClass);
        };
    }
}
