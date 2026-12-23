-- 仅用于首次创建空数据库，不是已有数据库的升级脚本。
-- 不包含删除表或删除数据语句；已存在同名表时应报错并检查，而非跳过。
CREATE DATABASE IF NOT EXISTS `Visyn` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `Visyn`;

CREATE TABLE `user` (
    id bigint AUTO_INCREMENT PRIMARY KEY,
    userAccount varchar(256) NOT NULL,
    userPassword varchar(512) NOT NULL,
    userName varchar(256),
    userAvatar varchar(1024),
    userProfile varchar(512),
    userRole varchar(256) NOT NULL DEFAULT 'user',
    editTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    createTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    isDelete tinyint NOT NULL DEFAULT 0,
    vipExpireTime datetime,
    vipCode varchar(128),
    vipNumber bigint,
    shareCode varchar(20),
    inviteUser bigint,
    UNIQUE KEY uk_userAccount (userAccount),
    INDEX idx_userName (userName)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE picture (
    id bigint AUTO_INCREMENT PRIMARY KEY,
    url varchar(512) NOT NULL,
    thumbnailUrl varchar(512),
    name varchar(128) NOT NULL,
    introduction varchar(512),
    category varchar(64),
    tags varchar(512),
    source_url varchar(2048),
    source_url_hash char(64),
    picSize bigint,
    picWidth int,
    picHeight int,
    picScale double,
    picFormat varchar(32),
    picColor varchar(16),
    userId bigint NOT NULL,
    spaceId bigint,
    reviewStatus int NOT NULL DEFAULT 0,
    reviewMessage varchar(512),
    reviewerId bigint,
    reviewTime datetime,
    createTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    editTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    isDelete tinyint NOT NULL DEFAULT 0,
    INDEX idx_name (name),
    INDEX idx_introduction (introduction),
    INDEX idx_category (category),
    INDEX idx_tags (tags),
    INDEX idx_userId (userId),
    INDEX idx_spaceId (spaceId),
    INDEX idx_reviewStatus (reviewStatus),
    UNIQUE KEY uk_picture_source_url_hash (source_url_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE space (
    id bigint AUTO_INCREMENT PRIMARY KEY,
    spaceName varchar(128),
    spaceLevel int DEFAULT 0,
    spaceType int NOT NULL DEFAULT 0,
    maxSize bigint DEFAULT 0,
    maxCount bigint DEFAULT 0,
    totalSize bigint DEFAULT 0,
    totalCount bigint DEFAULT 0,
    userId bigint NOT NULL,
    createTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    editTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    isDelete tinyint NOT NULL DEFAULT 0,
    INDEX idx_userId (userId),
    INDEX idx_spaceName (spaceName),
    INDEX idx_spaceLevel (spaceLevel),
    INDEX idx_spaceType (spaceType)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE space_user (
    id bigint AUTO_INCREMENT PRIMARY KEY,
    spaceId bigint NOT NULL,
    userId bigint NOT NULL,
    spaceRole varchar(128) DEFAULT 'viewer',
    createTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_spaceId_userId (spaceId, userId),
    INDEX idx_spaceId (spaceId),
    INDEX idx_userId (userId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE user_notification (
    id bigint AUTO_INCREMENT PRIMARY KEY,
    recipientId bigint NOT NULL,
    actorId bigint,
    type varchar(64) NOT NULL,
    title varchar(255) NOT NULL,
    content text,
    bizType varchar(64),
    bizId bigint,
    dataJson json,
    isRead tinyint NOT NULL DEFAULT 0,
    readTime datetime,
    dedupeKey varchar(128),
    createTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    isDelete tinyint NOT NULL DEFAULT 0,
    INDEX idx_recipient_read_delete_time (recipientId, isRead, isDelete, createTime, id),
    INDEX idx_recipient_delete_time (recipientId, isDelete, createTime, id),
    UNIQUE KEY uk_recipient_dedupe (recipientId, dedupeKey)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
