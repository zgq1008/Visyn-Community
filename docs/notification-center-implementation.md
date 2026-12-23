# 消息中心实现说明

## 1. 实现目标

本次实现为每个用户提供独立的站内消息中心，当前支持以下通知：

- 图片审核通过。
- 图片审核未通过，并携带拒绝原因。
- 被添加到团队空间。
- 被移出团队空间。
- 团队空间角色发生变化。

消息系统采用 MySQL、RabbitMQ 和 WebSocket 组合实现：

- MySQL 保存完整通知，是历史消息和未读状态的唯一可靠数据源。
- RabbitMQ 只广播“新通知已创建”事件，用于多实例实时分发。
- WebSocket 只向当前在线用户实时推送通知。
- 用户离线、RabbitMQ 暂时不可用或 WebSocket 断开时，通知仍保存在 MySQL 中，前端可以通过 REST 接口恢复。

## 2. 整体处理流程

```mermaid
flowchart LR
    A[图片审核或团队成员操作] --> B[开启 MySQL 事务]
    B --> C[更新业务数据]
    C --> D[写入 user_notification]
    D --> E{事务是否提交成功}
    E -- 否 --> F[回滚业务数据和通知]
    E -- 是 --> G[触发 NotificationCreatedEvent 的 AFTER_COMMIT 监听器]
    G --> H[有界线程池异步发送 RabbitMQ]
    H --> I[Fanout Exchange 广播到每个实例队列]
    I --> J{本实例是否有用户连接}
    J -- 否 --> K[直接确认消费]
    J -- 是 --> L[从 MySQL 查询通知 VO]
    L --> M[推送到该用户全部 WebSocket 连接]
```

这里最重要的原则是：业务操作是否成功只依赖数据库事务，不依赖 RabbitMQ 和 WebSocket。RabbitMQ 发布失败不会回滚已经成功的图片审核或团队成员操作。

## 3. 数据库改动

在 `sql/create_table.sql` 中增加了 `user_notification` 表。

主要字段如下：

| 字段 | 用途 |
| --- | --- |
| `recipientId` | 接收通知的用户 ID |
| `actorId` | 触发操作的用户 ID；系统消息允许为空 |
| `type` | 稳定的通知类型字符串 |
| `title`、`content` | 通知内容快照 |
| `bizType`、`bizId` | 关联的图片或空间 |
| `dataJson` | 各通知类型的扩展 JSON 数据 |
| `isRead`、`readTime` | 已读状态和阅读时间 |
| `dedupeKey` | 同一用户范围内的消息幂等键 |
| `isDelete` | MyBatis-Plus 逻辑删除字段 |

增加了以下索引：

- `(recipientId, isRead, isDelete, createTime, id)`：用于未读消息分页和计数。
- `(recipientId, isDelete, createTime, id)`：用于全部消息分页。
- 唯一索引 `(recipientId, dedupeKey)`：避免同一用户收到相同业务通知。

实体 `UserNotification` 使用：

- `@TableId(type = IdType.AUTO)` 映射自增主键。
- `@TableLogic` 映射逻辑删除。
- `String dataJson` 保存数据库 JSON，由 Service 统一完成序列化和反序列化。

## 4. 通知模型

### 4.1 通知类型

`NotificationTypeEnum` 使用稳定字符串值：

| 枚举 | 含义 |
| --- | --- |
| `PICTURE_REVIEW_PASSED` | 图片审核通过 |
| `PICTURE_REVIEW_REJECTED` | 图片审核拒绝 |
| `TEAM_MEMBER_INVITED` | 被直接加入团队空间 |
| `TEAM_MEMBER_REMOVED` | 被移出团队空间 |
| `TEAM_MEMBER_ROLE_CHANGED` | 团队角色发生变化 |

数据库、REST 返回值、RabbitMQ 事件和 WebSocket 消息都使用这些字符串，不依赖枚举的声明顺序。

### 4.2 内部创建命令

增加 `NotificationCreateCommand`，只供后端业务服务创建通知，包含：

- 接收者、操作者。
- 通知类型、标题和内容。
- 业务类型和业务 ID。
- 扩展数据对象。
- 幂等键。

没有提供面向前端的通知创建接口，防止普通用户伪造系统通知。

### 4.3 扩展数据

`NotificationDataVO` 根据消息类型选择性携带以下字段：

- 图片：`pictureName`、`thumbnailUrl`、`reviewStatus`、`reviewMessage`。
- 团队空间：`spaceName`、`spaceRole`、`oldRole`、`newRole`。

Service 使用 Hutool `JSONUtil` 将其序列化到 `dataJson`。读取历史通知时，如果某一行的 JSON 已损坏，只记录警告日志并令该条通知的 `data` 为 `null`，不会导致整个消息列表查询失败。

### 4.4 返回 VO

`UserNotificationVO` 返回：

- 通知 ID、类型及类型中文名称。
- 标题、内容。
- 业务类型和业务 ID。
- 结构化扩展数据。
- 已读状态、阅读时间、创建时间。
- 操作者的 ID、用户名和头像。

批量转换列表时会先收集操作者 ID，再批量查询用户，避免逐条查询产生 N+1 问题。

## 5. 通知基础服务和 REST API

`UserNotificationServiceImpl` 实现了以下能力：

- 创建并持久化通知。
- 查询当前用户的通知分页。
- 查询当前用户未读数量。
- 将当前用户的一条通知标记为已读。
- 将当前用户的全部通知标记为已读。
- 根据通知 ID 和接收者 ID 查询并转换通知 VO，供 RabbitMQ 消费者使用。

所有查询和更新都会强制附加 `recipientId=当前登录用户`，前端不能指定其他用户 ID。

消息列表固定使用以下顺序：

```text
createTime DESC, id DESC
```

单条已读接口具有幂等性：通知已经是已读状态时仍返回成功，但不存在或不属于当前用户的通知不会被修改。

### REST 接口

项目配置了 `/api` 上下文路径，因此实际接口如下：

| 方法 | 地址 | 用途 |
| --- | --- | --- |
| POST | `/api/notification/list/page` | 查询当前用户消息分页 |
| GET | `/api/notification/unread/count` | 查询未读数量 |
| POST | `/api/notification/read` | 单条已读 |
| POST | `/api/notification/read/all` | 全部已读 |

分页查询示例：

```json
{
  "current": 1,
  "pageSize": 20,
  "type": "TEAM_MEMBER_ROLE_CHANGED",
  "isRead": 0
}
```

`type` 和 `isRead` 可以省略。每页最多返回 50 条。

单条已读请求示例：

```json
{
  "id": "通知ID"
}
```

## 6. 图片审核通知

`PictureServiceImpl.doPictureReview` 增加了事务和并发保护。

处理过程：

1. 只接受审核通过或审核拒绝状态。
2. 审核拒绝时必须填写拒绝原因。
3. 查询图片，并确认当前状态为 `REVIEWING`。
4. 使用带旧状态条件的 SQL 更新：只有 `REVIEWING → PASS/REJECT` 能成功。
5. 在同一事务内为图片上传者写入通知。
6. 事务提交后才异步发布 RabbitMQ 事件。

条件更新可以防止两个管理员同时审核时生成两条结果通知。只有第一个更新成功的请求能够写入通知，后续请求会收到“图片已经被其他管理员审核”的错误。

管理员上传图片时原有的自动通过逻辑不调用该审核通知流程，因此不会给管理员自己生成审核通过通知。

## 7. 团队成员通知

原先 Controller 中直接执行的添加、删除和角色更新已迁移到 `SpaceUserServiceImpl` 的事务方法中。

### 7.1 添加成员

1. 校验用户、空间和角色。
2. 确认目标空间是团队空间。
3. 未指定角色时默认使用 `viewer`。
4. 保存 `space_user` 关联。
5. 在同一事务创建 `TEAM_MEMBER_INVITED` 通知。

当前通知语义是“管理员已直接将用户加入团队”，没有新增等待用户接受或拒绝的邀请状态。

### 7.2 移除成员

1. 删除前读取成员、角色和空间名称快照。
2. 删除成员关联。
3. 在同一事务创建 `TEAM_MEMBER_REMOVED` 通知。

即使用户已经失去空间访问权，通知仍能展示保存下来的空间名称和原角色，不需要再次访问空间数据。

### 7.3 修改角色

1. 要求新角色不能为空且必须是合法角色。
2. 新旧角色相同时直接返回，不更新数据库，也不创建通知。
3. 使用成员 ID 和旧角色作为条件更新，避免并发覆盖。
4. 通知扩展数据保存 `oldRole` 和 `newRole`。

团队操作中，如果操作者就是接收者本人，则跳过通知。

## 8. 事务提交后发布

通知落库后会发布本地 `NotificationCreatedEvent`。`NotificationRabbitPublisher` 使用：

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
@Async("notificationExecutor")
```

因此：

- 业务事务回滚时不会发送 RabbitMQ 事件。
- RabbitMQ 发布不会阻塞正常业务响应。
- RabbitMQ 发布失败只记录日志，不影响已经提交的数据库数据。

异步发布使用独立的有界线程池：

- 核心线程数 2。
- 最大线程数 4。
- 队列容量 200。
- 应用关闭时最多等待 10 秒。
- 队列满时丢弃本次实时提醒并记录错误；历史通知仍可从 MySQL 查询。

## 9. RabbitMQ 广播设计

### 9.1 Exchange 和实例队列

声明了持久化 Fanout Exchange：

```text
visyn.notification.push.exchange
```

每个后端实例创建自己的 `AnonymousQueue`，它具有以下特征：

- 非持久化。
- 独占。
- 自动删除。
- 自动绑定到 Fanout Exchange。

因此每个后端实例都会收到相同事件，并只负责向连接在本实例上的用户推送。如果多个实例共用同一个队列，事件只会被其中一个实例消费，无法保证用户所在实例收到事件。

### 9.2 RabbitMQ 事件内容

RabbitMQ 不传输完整通知，只传输：

```json
{
  "schemaVersion": 1,
  "notificationId": "通知ID",
  "recipientId": "接收用户ID",
  "notificationType": "TEAM_MEMBER_ROLE_CHANGED",
  "createdTime": "创建时间"
}
```

消费者先检查当前实例是否存在该用户的 WebSocket 连接。用户不在线时直接结束消费；用户在线时才查询 MySQL 并转换完整 VO。

### 9.3 发布和消费策略

已经配置：

- correlated publisher confirms。
- publisher returns。
- mandatory publish。
- 发布重试最多 3 次。
- 消费端自动确认。
- 消费失败最多重试 3 次。
- 最终失败后不重新入队，防止无限循环。

Confirm nack、消息无法路由以及发布异常都会记录包含通知 ID 或路由信息的日志。

## 10. WebSocket 实现

保留原有图片协作地址 `/api/ws/picture/edit`，新增独立通知地址：

```text
ws://host:port/api/ws/notification
wss://domain/api/ws/notification
```

### 10.1 握手鉴权

`NotificationHandshakeInterceptor` 使用现有 HttpSession 登录态：

- 未登录时拒绝握手。
- 登录成功后只将 `userId` 写入 WebSocket Session attributes。
- 不要求 `pictureId`，不复用图片协作握手拦截器。

### 10.2 连接管理

`NotificationWebSocketHandler` 使用：

```text
ConcurrentHashMap<Long, Set<WebSocketSession>>
```

一个用户可以同时存在多个设备或浏览器连接。每个连接都使用 `ConcurrentWebSocketSessionDecorator` 包装，避免多个线程同时写同一个 Session。

以下情况会清理连接：

- 客户端正常关闭。
- WebSocket 传输错误。
- 推送时发现连接已经关闭。
- 发送消息抛出异常。

单个设备发送失败不会阻止同一用户的其他设备收到通知。

### 10.3 推送格式

```json
{
  "event": "NOTIFICATION_CREATED",
  "notification": {
    "id": "通知ID",
    "type": "TEAM_MEMBER_ROLE_CHANGED",
    "typeText": "团队成员角色变更",
    "title": "团队角色已变更",
    "content": "你在团队空间《设计团队》中的角色已由 viewer 变更为 editor",
    "bizType": "SPACE",
    "bizId": "空间ID",
    "data": {
      "spaceName": "设计团队",
      "oldRole": "viewer",
      "newRole": "editor"
    },
    "isRead": false,
    "readTime": null,
    "createTime": "创建时间",
    "actor": {
      "id": "操作者ID",
      "userName": "管理员",
      "userAvatar": "头像地址"
    }
  }
}
```

WebSocket 只表示“有新通知”，不会自动将消息标记为已读。

### 10.4 跨域配置

WebSocket 不再使用通配符 `*`，允许来源通过环境变量配置：

```text
VISYN_WEBSOCKET_ALLOWED_ORIGINS=https://frontend.example.com
```

多个来源使用逗号分隔。本地默认允许 `http://localhost:5173` 和 `http://localhost:3000`。

## 11. RabbitMQ 配置

可以通过以下环境变量配置连接：

| 环境变量 | 默认值 |
| --- | --- |
| `VISYN_RABBITMQ_HOST` | `localhost` |
| `VISYN_RABBITMQ_PORT` | `5672` |
| `VISYN_RABBITMQ_USERNAME` | `guest` |
| `VISYN_RABBITMQ_PASSWORD` | 由部署者设置 |
| `VISYN_RABBITMQ_VHOST` | `/` |

生产环境应覆盖默认用户名、密码和允许的前端来源。

## 12. 前端接入建议

推荐前端按以下顺序接入：

1. 登录成功后查询第一页消息。
2. 查询未读数量。
3. 建立通知 WebSocket。
4. 收到 `NOTIFICATION_CREATED` 后根据通知 ID 去重。
5. 如果通知符合当前筛选条件，将其插入列表顶部。
6. 新通知未读时将角标加一。
7. 打开消息中心、WebSocket 重连或浏览器重新获得焦点时，重新请求未读数量。
8. 点击通知时，由目标业务接口重新校验图片或空间访问权限。

用户被移出团队后不应再跳转到该空间，只展示通知保存的空间快照。

WebSocket 断线期间不进行服务端消息重放，统一通过 REST 接口查询 MySQL 恢复。

## 13. 主要改动文件

| 文件 | 改动内容 |
| --- | --- |
| `pom.xml` | 增加 Spring AMQP 和 RabbitMQ Testcontainers 依赖 |
| `sql/create_table.sql` | 增加通知表及索引 |
| `application.yml` | 增加 RabbitMQ、重试和 WebSocket Origin 配置 |
| `UserNotificationController` | 消息中心 REST API |
| `UserNotificationServiceImpl` | 通知持久化、分页、未读和 VO 转换 |
| `NotificationFactory` | 集中构造通知内容、扩展数据和幂等键 |
| `PictureServiceImpl` | 图片审核事务和通知 |
| `SpaceUserServiceImpl` | 团队成员事务和通知 |
| `NotificationAsyncConfig` | 独立有界异步线程池 |
| `NotificationRabbitConfig` | Exchange、实例队列、绑定和确认回调 |
| `NotificationRabbitPublisher` | 事务提交后异步发布 |
| `NotificationPushConsumer` | 消费并触发本机 WebSocket 推送 |
| `NotificationHandshakeInterceptor` | 通知连接登录校验 |
| `NotificationWebSocketHandler` | 多设备连接注册、推送和清理 |

## 14. 测试结果

新增测试覆盖：

- 通知工厂生成的内容和拒绝原因。
- 通知保存、JSON 序列化和本地事件发布。
- 图片审核条件更新和并发失败场景。
- 团队成员加入通知。
- 离线用户跳过数据库查询。
- 在线用户查询通知并推送。
- 同一用户多个 WebSocket 连接同时接收消息。
- 使用真实 RabbitMQ Testcontainers 完成发布、消费和 WebSocket 推送集成测试。

本次消息中心相关测试共 9 个，全部通过。

完整项目测试共运行 40 个，其中 1 个原有的 `VisynApplicationTests` 因本地没有 Google Vision Application Default Credentials 而无法启动 ApplicationContext。该错误发生在 `GoogleVisionConfig` 创建客户端阶段，与消息中心实现无关。

## 15. 上线检查清单

- 执行 `user_notification` 建表 SQL。
- 创建生产 RabbitMQ 用户、密码和 vhost，并通过环境变量注入。
- 配置正确的 `VISYN_WEBSOCKET_ALLOWED_ORIGINS`。
- 确认反向代理允许 WebSocket Upgrade。
- 确认负载均衡器的空闲超时时间适合 WebSocket 长连接。
- 前端实现通知 ID 去重和 REST 补偿查询。
- 监控 RabbitMQ confirm nack、return、发布异常和异步线程池满日志。
- 验证两个后端实例分别建立独占队列，并能向各自连接的用户推送。
