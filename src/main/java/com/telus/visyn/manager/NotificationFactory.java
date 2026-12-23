package com.telus.visyn.manager;

import cn.hutool.core.util.StrUtil;
import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.SpaceUser;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.enums.PictureReviewStatusEnum;
import com.telus.visyn.model.vo.notification.NotificationDataVO;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 集中生成通知标题、内容、扩展数据和幂等键。
 */
@Component
public class NotificationFactory {

    private static final String BIZ_TYPE_PICTURE = "PICTURE";
    private static final String BIZ_TYPE_SPACE = "SPACE";

    public NotificationCreateCommand pictureReview(
            Picture picture,
            User actor,
            PictureReviewStatusEnum reviewStatus,
            String reviewMessage,
            Date reviewTime) {
        NotificationTypeEnum type = reviewStatus == PictureReviewStatusEnum.PASS
                ? NotificationTypeEnum.PICTURE_REVIEW_PASSED
                : NotificationTypeEnum.PICTURE_REVIEW_REJECTED;
        String pictureName = StrUtil.blankToDefault(picture.getName(), "未命名图片");

        NotificationDataVO data = new NotificationDataVO();
        data.setPictureName(pictureName);
        data.setThumbnailUrl(picture.getThumbnailUrl());
        data.setReviewStatus(reviewStatus.name());
        data.setReviewMessage(reviewStatus == PictureReviewStatusEnum.REJECT ? reviewMessage : null);

        NotificationCreateCommand command = baseCommand(
                picture.getUserId(), actor, type, BIZ_TYPE_PICTURE, picture.getId());
        if (reviewStatus == PictureReviewStatusEnum.PASS) {
            command.setTitle("图片审核通过");
            command.setContent(String.format("你上传的图片《%s》已通过审核", pictureName));
        } else {
            command.setTitle("图片未通过审核");
            command.setContent(String.format("你上传的图片《%s》未通过审核，原因：%s",
                    pictureName, reviewMessage));
        }
        command.setData(data);
        command.setDedupeKey(String.format("%s:picture:%s:%s",
                type.getValue(), picture.getId(), reviewTime.getTime()));
        return command;
    }

    public NotificationCreateCommand teamMemberAdded(Space space, SpaceUser member, User actor) {
        String spaceName = getSpaceName(space);
        NotificationDataVO data = new NotificationDataVO();
        data.setSpaceName(spaceName);
        data.setSpaceRole(member.getSpaceRole());

        NotificationCreateCommand command = baseCommand(
                member.getUserId(), actor, NotificationTypeEnum.TEAM_MEMBER_INVITED,
                BIZ_TYPE_SPACE, space.getId());
        command.setTitle("已加入团队空间");
        command.setContent(String.format("你已加入团队空间《%s》", spaceName));
        command.setData(data);
        command.setDedupeKey(String.format("%s:spaceUser:%s",
                NotificationTypeEnum.TEAM_MEMBER_INVITED.getValue(), member.getId()));
        return command;
    }

    public NotificationCreateCommand teamMemberRemoved(Space space, SpaceUser member, User actor) {
        String spaceName = getSpaceName(space);
        NotificationDataVO data = new NotificationDataVO();
        data.setSpaceName(spaceName);
        data.setSpaceRole(member.getSpaceRole());

        NotificationCreateCommand command = baseCommand(
                member.getUserId(), actor, NotificationTypeEnum.TEAM_MEMBER_REMOVED,
                BIZ_TYPE_SPACE, space.getId());
        command.setTitle("已被移出团队空间");
        command.setContent(String.format("你已被移出团队空间《%s》", spaceName));
        command.setData(data);
        command.setDedupeKey(String.format("%s:spaceUser:%s",
                NotificationTypeEnum.TEAM_MEMBER_REMOVED.getValue(), member.getId()));
        return command;
    }

    public NotificationCreateCommand teamRoleChanged(
            Space space,
            SpaceUser member,
            User actor,
            String oldRole,
            String newRole,
            Date changeTime) {
        String spaceName = getSpaceName(space);
        NotificationDataVO data = new NotificationDataVO();
        data.setSpaceName(spaceName);
        data.setOldRole(oldRole);
        data.setNewRole(newRole);

        NotificationCreateCommand command = baseCommand(
                member.getUserId(), actor, NotificationTypeEnum.TEAM_MEMBER_ROLE_CHANGED,
                BIZ_TYPE_SPACE, space.getId());
        command.setTitle("团队角色已变更");
        command.setContent(String.format("你在团队空间《%s》中的角色已由 %s 变更为 %s",
                spaceName, oldRole, newRole));
        command.setData(data);
        command.setDedupeKey(String.format("%s:spaceUser:%s:%s:%s:%s",
                NotificationTypeEnum.TEAM_MEMBER_ROLE_CHANGED.getValue(),
                member.getId(), oldRole, newRole, changeTime.getTime()));
        return command;
    }

    private NotificationCreateCommand baseCommand(
            Long recipientId,
            User actor,
            NotificationTypeEnum type,
            String bizType,
            Long bizId) {
        NotificationCreateCommand command = new NotificationCreateCommand();
        command.setRecipientId(recipientId);
        command.setActorId(actor == null ? null : actor.getId());
        command.setType(type);
        command.setBizType(bizType);
        command.setBizId(bizId);
        return command;
    }

    private String getSpaceName(Space space) {
        return StrUtil.blankToDefault(space.getSpaceName(), "未命名空间");
    }
}
