package com.telus.visyn.manager.websocket;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.manager.auth.SpaceUserAuthManager;
import com.telus.visyn.manager.auth.model.SpaceUserPermissionConstant;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import com.telus.visyn.service.PictureService;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.List;
import java.util.Map;

/**
 * WebSocket 握手拦截器 建立连接前要先校验
 */
@Slf4j
@Component
public class WsHandshakeInterceptor implements HandshakeInterceptor {

    @Resource
    private UserService userService;
    @Resource
    private PictureService pictureService;
    @Resource
    private SpaceService spaceService;
    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;
    /**
     * 在 WebSocket 握手之前执行的操作，可以用于验证请求、设置属性等。
     * @param request the current request
     * @param response the current response
     * @param wsHandler the target WebSocket handler
     * @param attributes 给WebSocket的Session会话设置属性
     * session; the provided attributes are copied, the original map is not used.
     * @return
     * @throws Exception
     */
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Map<String, Object> attributes) throws Exception {
        if(request instanceof ServletServerHttpRequest servletRequest){
            HttpServletRequest httpServletRequest = servletRequest.getServletRequest();
            //从请求中获取参数
            String pictureId=httpServletRequest.getParameter("pictureId");
            if(StrUtil.isBlank(pictureId)){
                log.error("缺少图片参数，拒绝握手");
                response.setStatusCode(HttpStatus.BAD_REQUEST);
                return false;
            }
            //获取当前登录用户
            User loginUser;
            try {
                loginUser = userService.getLoginUser(httpServletRequest);
            } catch (BusinessException e) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                log.debug("图片协作 WebSocket 握手因未登录被拒绝");
                return false;
            }
            if(ObjUtil.isEmpty(loginUser)){
                log.error("用户未登录，拒绝握手");
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            //校验用户是否有编辑当前图片的权限
            Picture picture = pictureService.getById(pictureId);
            if(ObjUtil.isEmpty(picture)){
                log.error("图片不存在，拒绝握手");
                response.setStatusCode(HttpStatus.NOT_FOUND);
                return false;
            }
            Long spaceId = picture.getSpaceId();
            Space space=null;
            if(spaceId!=null){
                space=spaceService.getById(spaceId);
                if(ObjUtil.isEmpty(space)){
                    log.error("图片所属空间不存在，拒绝握手");
                    response.setStatusCode(HttpStatus.NOT_FOUND);
                    return false;
                }
                if(space.getSpaceType()!= SpaceTypeEnum.TEAM.getValue()){
                    log.error("图片所属空间不是团队空间，拒绝握手");
                    response.setStatusCode(HttpStatus.FORBIDDEN);
                    return false;
                }
            }
            //获取用户权限列表  用于多个管理员同时编辑公共图库的图片以及团队空间的图片
            List<String> permissionList = spaceUserAuthManager.getPermissionList(space, loginUser);
            if(!permissionList.contains(SpaceUserPermissionConstant.PICTURE_EDIT)){
                log.error("用户没有编辑图片的权限，拒绝握手");
                response.setStatusCode(HttpStatus.FORBIDDEN);
                return false;
            }
            //设置用户登录信息等到WebSocket会话中
            attributes.put("user",loginUser);
            attributes.put("userId",loginUser.getId());
            attributes.put("pictureId",Long.valueOf(pictureId));
            return true;
        }
        response.setStatusCode(HttpStatus.BAD_REQUEST);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, @Nullable Exception exception) {

    }
}
