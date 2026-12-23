package com.telus.visyn.manager.websocket;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.telus.visyn.manager.websocket.disruptor.PictureEditEventProducer;
import com.telus.visyn.manager.websocket.model.PictureEditMessageTypeEnum;
import com.telus.visyn.manager.websocket.model.PictureEditActionEnum;
import com.telus.visyn.manager.websocket.model.PictureEditRequestMessage;
import com.telus.visyn.manager.websocket.model.PictureEditResponseMessage;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.vo.UserVO;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 图片编辑 WebSocket 处理器
 */
@Component
@Slf4j
public class PictureEditHandler extends TextWebSocketHandler {

    @Resource
    private UserService userService;

    //每张图片的编辑状态 key：pictureId value：当前正在编辑的用户的Id  使用并发的HashMap来保证线程安全
    private final Map<Long,Long> pictureEditingUsers=new ConcurrentHashMap<>();
    // 锁属于具体会话，同一账号的另一个标签页不能释放它。
    private final Map<Long,String> pictureEditingSessions = new ConcurrentHashMap<>();

    //保存所有连接的会话 key：pictureId value：用户会话集合 使用并发的HashMap来保证线程安全
    private final Map<Long, Set<WebSocketSession>> pictureSessions=new ConcurrentHashMap<>();
    @Resource
    @Lazy
    private PictureEditEventProducer pictureEditEventProducer;

    /**
     * 连接建立成功
     * @param session
     * @throws Exception
     */
    @Override
    public synchronized void afterConnectionEstablished(WebSocketSession session) throws Exception {
        // 连接建立后处理逻辑
        super.afterConnectionEstablished(session);
        //保存会话到集合中
        User user = (User)session.getAttributes().get("user");
        Long pictureId = (Long)session.getAttributes().get("pictureId");
        pictureSessions.putIfAbsent(pictureId,ConcurrentHashMap.newKeySet());
        pictureSessions.get(pictureId).add(session);
        sendEditingState(session, pictureId);
        //构造响应，发送某个用户进入编辑状态的消息给其他用户
        PictureEditResponseMessage responseMessage=new PictureEditResponseMessage();
        responseMessage.setType(PictureEditMessageTypeEnum.INFO.getValue());
        String message=String.format("用户 %s 已连接协作",user.getUserName());
        responseMessage.setMessage(message);
        responseMessage.setUser(userService.getUserVO(user));
        //广播给所有用户
        broadcastToPicture(pictureId,responseMessage);

    }

    /**
     * 收到前端发送的消息 根据类别处理消息
     * @param session
     * @param message
     * @throws Exception
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        // 处理接收到的文本消息
        super.handleTextMessage(session, message);
        //获取消息内容 将json转换为PictureEditMessage
        PictureEditRequestMessage pictureEditRequestMessage = JSONUtil.toBean(message.getPayload(), PictureEditRequestMessage.class);//将json字符串转换为PictureEditMessage对象
        //String type=pictureEditRequestMessage.getType();
        //PictureEditMessageTypeEnum pictureEditMessageTypeEnum=PictureEditMessageTypeEnum.getEnumByValue(type);

        //从session中获取到公共参数
        User user = (User)session.getAttributes().get("user");
        Long pictureId = (Long)session.getAttributes().get("pictureId");

        //根据消息类型处理消息
        /**
         * 改成生产消息到Disruptor中处理
         */
        pictureEditEventProducer.publishEvent(pictureEditRequestMessage,session,user,pictureId);
//        switch(pictureEditMessageTypeEnum){
//            case ENTER_EDIT:
//                //处理进入编辑状态消息
//                handleEnterEditMessage(pictureEditRequestMessage,session,user,pictureId);
//            case EXIT_EDIT:
//                //处理退出编辑状态消息
//                handleExitEditMessage(pictureEditRequestMessage,session,user,pictureId);
//                break;
//            case EDIT_ACTION:
//                //处理编辑操作消息
//                handleEditActionMessage(pictureEditRequestMessage,session,user,pictureId);
//                break;
//            default:
//                //未知类型的消息
//                PictureEditResponseMessage pictureEditResponseMessage=new PictureEditResponseMessage();
//                pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.ERROR.getValue());
//                pictureEditResponseMessage.setMessage("消息类型错误");
//                pictureEditResponseMessage.setUser(userService.getUserVO(user));
//                session.sendMessage(new TextMessage(JSONUtil.toJsonStr(pictureEditResponseMessage)));
//                break;
//        }
    }

    /**
     * 进入编辑状态
     * @param pictureEditRequestMessage
     * @param session
     * @param user
     * @param pictureId
     */
    public synchronized void handleEnterEditMessage(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) throws IOException {
        //没有用户正在编辑该图片 才能进入图片
        if (!session.isOpen() || !pictureSessions.getOrDefault(pictureId, Set.of()).contains(session)) return;
        if(!pictureEditingUsers.containsKey(pictureId)){
            pictureEditingUsers.put(pictureId,user.getId());
            pictureEditingSessions.put(pictureId, session.getId());
            //构造响应 发送加入编辑的消息通知
            PictureEditResponseMessage responseMessage=new PictureEditResponseMessage();
            responseMessage.setType(PictureEditMessageTypeEnum.ENTER_EDIT.getValue());
            String message=String.format("用户 %s 开始编辑图片",user.getUserName());
            responseMessage.setMessage(message);
            responseMessage.setUser(userService.getUserVO(user));
            //广播给所有用户
            broadcastToPicture(pictureId,responseMessage);
        } else {
            sendError(session, "已有用户正在编辑，请等待编辑者退出");
            sendEditingState(session, pictureId);
        }
    }

    /**
     * 退出编辑状态
     * @param pictureEditRequestMessage
     * @param session
     * @param user
     * @param pictureId
     */
    public synchronized void handleExitEditMessage(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) {
        //确实是当前的编辑者 才能退出编辑状态
        Long editingUserId = pictureEditingUsers.get(pictureId);
        if(editingUserId!=null && editingUserId.equals(user.getId())
                && session.getId().equals(pictureEditingSessions.get(pictureId))){
            pictureEditingUsers.remove(pictureId);
            pictureEditingSessions.remove(pictureId);
            //构造响应 发送退出编辑的消息通知
            PictureEditResponseMessage responseMessage=new PictureEditResponseMessage();
            responseMessage.setType(PictureEditMessageTypeEnum.EXIT_EDIT.getValue());
            String message=String.format("用户 %s 退出编辑图片",user.getUserName());
            responseMessage.setMessage(message);
            responseMessage.setUser(userService.getUserVO(user));
            //广播给所有用户
            try {
                broadcastToPicture(pictureId,responseMessage);
            } catch (IOException e) {
                log.error("广播退出编辑消息失败",e);
            }
        } else if (session.isOpen()) {
            try {
                sendError(session, "当前会话未持有编辑权限");
                sendEditingState(session, pictureId);
            } catch (IOException e) {
                log.error("同步编辑状态失败", e);
            }
        }
    }

    /**
     * 处理编辑操作
     * @param pictureEditRequestMessage
     * @param session
     * @param user
     * @param pictureId
     */
    public synchronized void handleEditActionMessage(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) throws IOException {
        //判断
        //正在编辑的用户id
        Long editingUserId = pictureEditingUsers.get(pictureId);
        String editAction = pictureEditRequestMessage.getEditAction();
        PictureEditActionEnum actionEnum = PictureEditActionEnum.getEnumByValue(editAction);
        if(actionEnum==null){
            log.error("无效的编辑动作");
            return;
        }
        //确实是当前的编辑者
        if(editingUserId!=null && editingUserId.equals(user.getId())
                && session.getId().equals(pictureEditingSessions.get(pictureId))){
            //处理编辑操作
            //构造响应 发送加入编辑的消息通知
            PictureEditResponseMessage responseMessage=new PictureEditResponseMessage();
            responseMessage.setType(PictureEditMessageTypeEnum.EDIT_ACTION.getValue());
            String message=String.format("用户 %s 执行了 %s",user.getUserName(), actionEnum.getText());
            responseMessage.setMessage(message);
            responseMessage.setEditAction(editAction);
            responseMessage.setUser(userService.getUserVO(user));
            //广播给除了当前用户之外的所有用户 否则会造成重复broadcast编辑
            broadcastToPicture(pictureId,responseMessage,session);
        }
    }


    @Override
    public synchronized void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        // 连接关闭后处理逻辑
        super.afterConnectionClosed(session, status);
        //移除当前用户的编辑状态
        //从session中获取到公共参数
        User user = (User)session.getAttributes().get("user");
        Long pictureId = (Long)session.getAttributes().get("pictureId");

        handleExitEditMessage(null,session,user,pictureId);
        //从会话集合中移除当前会话
        Set<WebSocketSession> sessionSet = pictureSessions.get(pictureId);
        if(sessionSet!=null){
            sessionSet.remove(session);
            if(sessionSet.isEmpty()){
                pictureSessions.remove(pictureId);
            }
        }
        //构造响应 发送退出编辑的消息通知
        PictureEditResponseMessage responseMessage=new PictureEditResponseMessage();
        responseMessage.setType(PictureEditMessageTypeEnum.INFO.getValue());
        String message=String.format("用户 %s 断开连接",user.getUserName());
        responseMessage.setMessage(message);
        responseMessage.setUser(userService.getUserVO(user));
        //广播给所有用户
        broadcastToPicture(pictureId,responseMessage);
    }

    /**
     * 广播消息给所有正在编辑同一张图片的用户 支持排除某个会话不接收消息
     * @param pictureId
     * @param pictureEditResponseMessage
     * @param excludeSession 被排除的会话，通常是发送消息的会话
     */
    private void broadcastToPicture(Long pictureId, PictureEditResponseMessage pictureEditResponseMessage,
                                    WebSocketSession excludeSession) throws IOException {
        Set<WebSocketSession> sessionSet = pictureSessions.get(pictureId);
        if(CollUtil.isNotEmpty(sessionSet)){
            //创建ObjectMapper对象 用于将消息对象转换为JSON字符串
            ObjectMapper objectMapper=new ObjectMapper();
            //配置序列化 将Long类型转换为字符串 避免精度丢失
            SimpleModule module=new SimpleModule();
            module.addSerializer(Long.class, ToStringSerializer.instance);
            module.addSerializer(Long.TYPE, ToStringSerializer.instance);//将Long类型和long类型都注册为字符串序列化
            objectMapper.registerModule(module);
            //序列化成JSON字符串
            String message = objectMapper.writeValueAsString(pictureEditResponseMessage);//将消息对象转换为JSON字符串 但是响应信息里包含了用户信息 转换类型
            TextMessage textMessage=new TextMessage(message);
            for (WebSocketSession session : sessionSet) {
                //排除掉的Session不发送消息
                if(excludeSession!=null && session.equals(excludeSession)){
                    continue;
                }
                if(session.isOpen()){//判断当前会话是否还在连接中
                    try {
                        session.sendMessage(textMessage);
                    } catch (IOException | IllegalStateException e) {
                        // 单个连接异常不能阻断其他成员收到退出编辑通知。
                        log.warn("发送协作消息失败，session={}", session.getId(), e);
                    }
                }
            }
        }
    }

    /**
     * 广播消息给所有正在编辑同一张图片的用户  不排除任何会话
     * @param pictureId
     * @param pictureEditResponseMessage
     */
    private void broadcastToPicture(Long pictureId, PictureEditResponseMessage pictureEditResponseMessage) throws IOException {
        broadcastToPicture(pictureId, pictureEditResponseMessage, null);
    }

    private void sendError(WebSocketSession session, String message) throws IOException {
        PictureEditResponseMessage response = new PictureEditResponseMessage();
        response.setType(PictureEditMessageTypeEnum.ERROR.getValue());
        response.setMessage(message);
        sendToSession(session, response);
    }

    // 连接不授予编辑权；以独立消息同步服务器当前锁状态（user=null 表示空闲）。
    private void sendEditingState(WebSocketSession session, Long pictureId) throws IOException {
        PictureEditResponseMessage response = new PictureEditResponseMessage();
        response.setType("EDIT_STATE");
        String ownerSessionId = pictureEditingSessions.get(pictureId);
        for (WebSocketSession candidate : pictureSessions.getOrDefault(pictureId, Set.of())) {
            if (candidate.getId().equals(ownerSessionId)) {
                response.setUser(userService.getUserVO((User) candidate.getAttributes().get("user")));
                break;
            }
        }
        sendToSession(session, response);
    }

    private void sendToSession(WebSocketSession session, PictureEditResponseMessage response) throws IOException {
        if (!session.isOpen()) return;
        ObjectMapper mapper = new ObjectMapper();
        SimpleModule module = new SimpleModule();
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        mapper.registerModule(module);
        session.sendMessage(new TextMessage(mapper.writeValueAsString(response)));
    }
}
