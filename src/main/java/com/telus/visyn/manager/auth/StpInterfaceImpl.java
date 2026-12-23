package com.telus.visyn.manager.auth;

import cn.dev33.satoken.stp.StpInterface;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import cn.hutool.http.ContentType;
import cn.hutool.http.Header;
import cn.hutool.json.JSONUtil;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.manager.auth.model.SpaceUserPermissionConstant;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.SpaceUser;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.SpaceRoleEnum;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import com.telus.visyn.service.PictureService;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.SpaceUserService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.*;


/**
 * 自定义权限加载接口实现类
 */
@Component    // 保证此类被 SpringBoot 扫描，完成 Sa-Token 的自定义权限验证扩展
public class StpInterfaceImpl implements StpInterface {

	@Resource
	private UserService userService;
	@Resource
	private SpaceUserAuthManager spaceUserAuthManager;
	@Resource
	private SpaceService spaceService;
	@Resource
	private SpaceUserService spaceUserService;
	@Resource
	private PictureService pictureService;

	//获取上下文请求路径 默认是/api
	@Value("${server.servlet.context-path}")
	private String contextPath;

	

	/**
	 * 本项目不使用
	 * */
	@Override
	public List<String> getRoleList(Object loginId, String loginType) {
		return new ArrayList<>();
	}


	/**
	 * 从请求获取上下文对象
	 * 也可以通过ThreadLocal传递上下文对象 但是需要在拦截器中设置
	 */
	private SpaceUserAuthContext getAuthContextByRequest(){
		HttpServletRequest request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
		String contentType = request.getHeader(Header.CONTENT_TYPE.getValue());
		SpaceUserAuthContext authRequest;
		//获取请求参数 兼容Get和Post请求
		if(StrUtil.startWithIgnoreCase(contentType, ContentType.JSON.getValue())) {
			String body= JakartaServletUtil.getBody(request);;//获取请求体 但是只能获取一次 加入RequestWrapper使之能够多次请求
			authRequest= JSONUtil.toBean(body, SpaceUserAuthContext.class);//json请求
		}else{
			Map<String,String> paramMap=JakartaServletUtil.getParamMap(request);//获取请求参数
			authRequest= BeanUtil.toBean(paramMap, SpaceUserAuthContext.class);//表单请求
		}
		//根据请求路径区分id字段的含义
		Long id = authRequest.getId();
		if(ObjUtil.isNotNull(id)){
			//获取业务请求路径的业务前缀
			String requestURI = request.getRequestURI();
			//先替换掉上下文，剩余的就是前缀   删除/api
			String partURI = requestURI.replace(contextPath + "/", "");
			//获取前缀的第一个斜杠前的字符串 获取模块名
			String moduleName = StrUtil.subBefore(partURI, "/", false);
			switch (moduleName) {
				case "picture":
					authRequest.setPictureId(id);
					break;
				case "spaceUser":
					authRequest.setSpaceUserId(id);
					break;
				case "space":
					authRequest.setSpaceId(id);
					break;
				default:
					// 处理其他模块
			}
		}
		return authRequest;
	}

	/**
	 * 获取一个账号所拥有的权限集合
	 * @param loginId  账号id
	 * @param loginType 账号类型
	 * @return
	 * 判断是否为空间权限校验
	 *         ↓
	 * 读取请求中的图片/空间/成员信息
	 *         ↓
	 * 获取当前登录用户
	 *         ↓
	 * 确定请求操作的是哪种资源
	 *         ↓
	 * 公共图库 / 私有空间 / 团队空间
	 *         ↓
	 * 返回当前用户拥有的权限列表
	 */
	public List<String> getPermissionList(Object loginId, String loginType) {
		// 判断 loginType，仅对类型为 "space" 进行权限校验
		if (!StpKit.SPACE_TYPE.equals(loginType)) {
			return new ArrayList<>();
		}
		// 管理员权限，表示权限校验通过
		List<String> ADMIN_PERMISSIONS = spaceUserAuthManager.getPermissionsByRole(SpaceRoleEnum.ADMIN.getValue());
		// 获取上下文对象
		SpaceUserAuthContext authContext = getAuthContextByRequest();
		// 如果所有字段都为空，表示查询公共图库，可以通过
		if (isAllFieldsNull(authContext)) {
			return ADMIN_PERMISSIONS;
		}
		// loginId 就是用户 ID。直接查询用户，避免把会话中保存的 Long 错误转换为 User。
		Long userId;
		try {
			userId = Long.valueOf(String.valueOf(loginId));
		} catch (NumberFormatException e) {
			throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无效的空间登录态");
		}
		User loginUser = userService.getById(userId);
		if (loginUser == null) {
			throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "用户未登录");
		}
		// 优先从上下文中获取 SpaceUser 对象
		SpaceUser spaceUser = authContext.getSpaceUser();
		if (spaceUser != null) {
			return spaceUserAuthManager.getPermissionsByRole(spaceUser.getSpaceRole());
		}
		// 如果有 spaceUserId，必然是团队空间，通过数据库查询 SpaceUser 对象
		Long spaceUserId = authContext.getSpaceUserId();
		if (spaceUserId != null) {
			spaceUser = spaceUserService.getById(spaceUserId);
			if (spaceUser == null) {
				throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "未找到空间用户信息");
			}
			// 取出当前登录用户对应的 spaceUser
			SpaceUser loginSpaceUser = spaceUserService.lambdaQuery()
					.eq(SpaceUser::getSpaceId, spaceUser.getSpaceId())
					.eq(SpaceUser::getUserId, userId)
					.one();
			if (loginSpaceUser == null) {
				return new ArrayList<>();
			}
			// 这里会导致管理员在私有空间没有权限，可以再查一次库处理
			return spaceUserAuthManager.getPermissionsByRole(loginSpaceUser.getSpaceRole());
		}
		// 如果没有 spaceUserId，尝试通过 spaceId 或 pictureId 获取 Space 对象并处理
		Long spaceId = authContext.getSpaceId();
		if (spaceId == null) {
			// 如果没有 spaceId，通过 pictureId 获取 Picture 对象和 Space 对象
			Long pictureId = authContext.getPictureId();
			// 图片 id 也没有，则默认通过权限校验
			if (pictureId == null) {
				return ADMIN_PERMISSIONS;
			}
			Picture picture = pictureService.lambdaQuery()
					.eq(Picture::getId, pictureId)
					.select(Picture::getId, Picture::getSpaceId, Picture::getUserId)
					.one();
			if (picture == null) {
				throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "未找到图片信息");
			}
			spaceId = picture.getSpaceId();
			// 公共图库，仅本人或管理员可操作
			if (spaceId == null) {
				if (picture.getUserId().equals(userId) || userService.isAdmin(loginUser)) {
					return ADMIN_PERMISSIONS;
				} else {
					// 不是自己的图片，仅可查看
					return Collections.singletonList(SpaceUserPermissionConstant.PICTURE_VIEW);
				}
			}
		}
		// 获取 Space 对象
		Space space = spaceService.getById(spaceId);
		if (space == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "未找到空间信息");
		}
		// 根据 Space 类型判断权限
		if (space.getSpaceType() == SpaceTypeEnum.PRIVATE.getValue()) {
			// 私有空间，仅本人或管理员有权限
			if (space.getUserId().equals(userId) || userService.isAdmin(loginUser)) {
				return ADMIN_PERMISSIONS;
			} else {
				return new ArrayList<>();
			}
		} else {
			// 团队空间，查询 SpaceUser 并获取角色和权限
			spaceUser = spaceUserService.lambdaQuery()
					.eq(SpaceUser::getSpaceId, spaceId)
					.eq(SpaceUser::getUserId, userId)
					.one();
			if (spaceUser == null) {
				return new ArrayList<>();
			}
			return spaceUserAuthManager.getPermissionsByRole(spaceUser.getSpaceRole());
		}
	}

	private boolean isAllFieldsNull(Object object) {
		if (object == null) {
			return true; // 对象本身为空
		}
		// 获取所有字段并判断是否所有字段都为空
		return Arrays.stream(ReflectUtil.getFields(object.getClass()))
				// 获取字段值
				.map(field -> ReflectUtil.getFieldValue(object, field))
				// 检查是否所有字段都为空
				.allMatch(ObjectUtil::isEmpty);
	}


}
