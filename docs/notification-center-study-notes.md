# Visyn 消息中心学习笔记：REST + RabbitMQ + WebSocket

## 一、这套消息中心解决什么问题

Visyn 当前需要在以下业务发生时通知用户：

- 用户上传的图片审核通过。
- 用户上传的图片审核未通过，并展示拒绝原因。
- 用户被管理员添加到团队空间。
- 用户被管理员移出团队空间。
- 用户在团队空间中的角色发生变化。

这类功能同时包含两个需求：

1. **可靠保存**：用户离线时也不能丢失通知，下次进入消息中心仍能看到。
2. **实时提醒**：用户在线时，不需要反复刷新页面就能立即看到新通知和未读角标。

因此，项目没有只使用 WebSocket，也没有让 RabbitMQ 保存完整的历史通知，而是采用下面的职责划分：

```text
MySQL      = 通知的可靠数据源
REST       = 历史查询和已读状态管理
RabbitMQ   = 后端多实例之间的新通知广播
WebSocket  = 后端实例到在线浏览器的最后一段实时推送
```

完整链路如下：

```mermaid
sequenceDiagram
    participant Admin as 管理员前端
    participant API as 业务 REST 接口
    participant Biz as 业务 Service
    participant DB as MySQL
    participant Event as 事务事件监听器
    participant MQ as RabbitMQ Fanout
    participant Consumer as 各后端实例消费者
    participant WS as WebSocket Handler
    participant User as 用户前端

    Admin->>API: 提交审核或团队成员操作
    API->>Biz: 调用事务方法
    Biz->>DB: 更新业务数据
    Biz->>DB: 插入 user_notification
    Biz-->>Event: 发布 NotificationCreatedEvent
    DB-->>Biz: 提交事务
    Biz-->>Admin: 返回业务成功
    Event->>MQ: AFTER_COMMIT 异步发布精简事件
    MQ-->>Consumer: 广播到每个实例的临时队列
    Consumer->>WS: 检查本机是否有该用户连接
    alt 用户连接在本实例
        Consumer->>DB: 按通知 ID 查询完整通知
        DB-->>Consumer: UserNotificationVO
        Consumer->>WS: 推送通知
        WS-->>User: NOTIFICATION_CREATED
    else 用户离线或连接在其他实例
        Consumer-->>Consumer: 本实例结束消费
    end
```

---

## 二、使用 REST、RabbitMQ 和 WebSocket 前的配置

## 2.1 MySQL 前置配置

虽然题目重点是 REST、RabbitMQ 和 WebSocket，但消息中心必须先有 MySQL 表，因为历史消息、未读状态和消息内容都以数据库为准。

建表语句位于：

```text
sql/create_table.sql
```

需要在目标数据库执行 `user_notification` 建表语句。核心字段包括：

| 字段 | 说明 |
| --- | --- |
| `id` | 通知主键 |
| `recipientId` | 接收者用户 ID |
| `actorId` | 触发操作的用户 ID，系统消息可以为空 |
| `type` | 通知类型字符串 |
| `title` | 标题快照 |
| `content` | 内容快照 |
| `bizType` | 业务类型，例如 `PICTURE`、`SPACE` |
| `bizId` | 图片 ID 或空间 ID |
| `dataJson` | 不同通知类型的扩展 JSON |
| `isRead` | `0` 未读，`1` 已读 |
| `readTime` | 阅读时间 |
| `dedupeKey` | 幂等键 |
| `createTime` | 创建时间 |
| `updateTime` | 更新时间 |
| `isDelete` | MyBatis-Plus 逻辑删除字段 |

表中建立了两组面向用户消息分页的组合索引，以及 `(recipientId, dedupeKey)` 唯一索引。

这里将 `recipientId` 放在索引前面，是因为所有消息中心查询都必须先限定当前用户。

## 2.2 REST 前置配置

REST 接口本身不需要额外中间件，但需要满足以下条件：

1. Spring MVC 已启用。项目通过 Spring Boot Web Starter 提供 REST 能力。
2. 用户已经登录，并且登录态存在于现有 HttpSession 中。
3. 前端请求需要携带登录 Cookie。
4. 如果前后端跨域，需要允许携带凭据，前端请求使用 `credentials: "include"` 或 Axios 的 `withCredentials: true`。
5. 项目的上下文路径是 `/api`，所以 Controller 中的 `/notification` 最终会变成 `/api/notification`。

例如 Axios 可以配置：

```javascript
const api = axios.create({
  baseURL: "/api",
  withCredentials: true,
});
```

REST 消息接口不接收 `recipientId`。后端始终从当前登录 Session 取得用户，不能相信前端提交的用户 ID。

## 2.3 RabbitMQ 前置配置

项目已经在 `pom.xml` 中增加：

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-amqp</artifactId>
</dependency>
```

运行项目前，需要准备 RabbitMQ 服务。开发环境可以使用本机 RabbitMQ，也可以使用 Docker：

```bash
docker run -d --name visyn-rabbitmq \
  -p 5672:5672 \
  -p 15672:15672 \
  rabbitmq:4.1-management-alpine
```

其中：

- `5672` 是应用连接 RabbitMQ 的 AMQP 端口。
- `15672` 是 RabbitMQ 管理页面端口。

应用通过环境变量读取连接信息：

| 环境变量 | 本地默认值 | 说明 |
| --- | --- | --- |
| `VISYN_RABBITMQ_HOST` | `localhost` | RabbitMQ 地址 |
| `VISYN_RABBITMQ_PORT` | `5672` | AMQP 端口 |
| `VISYN_RABBITMQ_USERNAME` | `guest` | 用户名 |
| `VISYN_RABBITMQ_PASSWORD` | 由部署者设置 | 密码 |
| `VISYN_RABBITMQ_VHOST` | `/` | Virtual Host |

生产环境不要继续使用 `guest/guest`，应创建独立用户和 vhost，并按最小权限授权。

`application.yml` 中还启用了：

```yaml
spring:
  rabbitmq:
    publisher-confirm-type: correlated
    publisher-returns: true
    template:
      mandatory: true
      retry:
        enabled: true
        max-attempts: 3
    listener:
      simple:
        acknowledge-mode: auto
        default-requeue-rejected: false
        retry:
          enabled: true
          max-attempts: 3
```

这些配置分别用于确认消息是否被 Broker 接收、发现消息是否无法路由、限制发布和消费重试次数，以及避免失败消息无限重新入队。

## 2.4 WebSocket 前置配置

项目使用 Spring 原生 WebSocket，不使用 STOMP。

WebSocket 注册在：

```text
/ws/notification
```

加上项目 `/api` 上下文路径后，实际地址为：

```text
开发环境：ws://localhost:18081/api/ws/notification
HTTPS 环境：wss://你的域名/api/ws/notification
```

WebSocket 握手也依赖现有 HttpSession，所以浏览器连接时必须能带上登录 Cookie。同源连接会自动携带 Cookie；跨域场景需要正确设置 Cookie 的 Domain、SameSite、Secure 和 CORS 策略。

允许连接的前端来源通过环境变量配置：

```text
VISYN_WEBSOCKET_ALLOWED_ORIGINS=https://frontend.example.com
```

多个域名使用逗号分隔：

```text
VISYN_WEBSOCKET_ALLOWED_ORIGINS=https://a.example.com,https://b.example.com
```

本地默认允许：

```text
http://localhost:5173,http://localhost:3000
```

生产环境如果使用 Nginx，还要允许 WebSocket 升级：

```nginx
location /api/ws/ {
    proxy_pass http://visyn_backend;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_read_timeout 300s;
}
```

---

## 三、REST、RabbitMQ 和 WebSocket 分别负责什么

## 3.1 REST：查询事实和修改状态

REST 负责客户端主动发起的操作：

- 查询通知列表。
- 查询未读数量。
- 标记一条通知已读。
- 标记全部通知已读。

REST 查询的是 MySQL 中的最终状态，因此它是断线恢复的基础。

假设用户离线期间产生了五条通知：

- WebSocket 无法推送，因为用户没有连接。
- RabbitMQ 临时队列也不用于保存离线消息。
- 五条通知已经写入 MySQL。
- 用户下次登录后通过 REST 查询，仍能获得这五条通知。

这就是“实时消息可以暂时错过，但站内通知不能丢”的实现方式。

## 3.2 RabbitMQ：在后端实例之间广播事件

RabbitMQ 的作用不是把消息永久保存给用户，而是告诉每个后端实例：

> 某个用户有一条新的数据库通知，如果该用户连接在你这个实例上，请立即推送。

项目声明了一个持久化 Fanout Exchange：

```text
visyn.notification.push.exchange
```

每个后端实例启动时都会创建一个不同的临时队列：

```text
实例 A → spring.gen-随机队列A
实例 B → spring.gen-随机队列B
实例 C → spring.gen-随机队列C
```

这三个队列都绑定到同一个 Fanout Exchange。一条事件发布后，三个实例都会收到。

为什么不能三个实例共用同一个队列？

因为共用队列属于竞争消费，一条事件只会交给其中一个实例。假如用户 WebSocket 连接在实例 B，但事件被实例 A 消费，实例 A 找不到该用户连接，用户就无法收到实时提醒。

使用 Fanout + 每实例独立队列后，实例 B 一定也会收到事件，然后向本实例的用户连接推送。

## 3.3 WebSocket：向在线浏览器主动推送

普通 HTTP 请求只能由浏览器主动请求服务器。WebSocket 建立长连接后，服务器可以在新通知产生时主动向浏览器发送数据。

WebSocket 在本功能中只做最后一段传输：

```text
当前后端实例 → 当前实例上的在线用户浏览器
```

它不承担以下职责：

- 不保存历史通知。
- 不修改已读状态。
- 不负责跨后端实例传递事件。
- 不提供断线消息重放。

## 3.4 MySQL：为什么仍然是核心

如果只使用 RabbitMQ + WebSocket，会出现以下问题：

- 用户离线时没有 WebSocket 连接。
- 实例临时队列在实例重启后自动删除。
- WebSocket 发送成功并不代表用户已经阅读。
- 浏览器刷新后需要重新构造完整消息列表。

因此完整通知必须先保存到 MySQL。RabbitMQ 消息只携带通知 ID 等精简字段，消费者需要推送时再从数据库查询完整通知。

---

## 四、通知数据和代码模型

## 4.1 `UserNotification` 实体

`UserNotification` 对应 `user_notification` 表。

其中：

```java
@TableId(type = IdType.AUTO)
private Long id;

@TableLogic
private Integer isDelete;

private String dataJson;
```

- `id` 使用数据库自增。
- `isDelete` 由 MyBatis-Plus 自动附加逻辑删除条件。
- `dataJson` 保持为字符串，避免实体层和具体通知结构强耦合。

## 4.2 `NotificationTypeEnum`

通知类型使用字符串枚举：

```java
PICTURE_REVIEW_PASSED("PICTURE_REVIEW_PASSED", "图片审核通过")
PICTURE_REVIEW_REJECTED("PICTURE_REVIEW_REJECTED", "图片审核拒绝")
TEAM_MEMBER_INVITED("TEAM_MEMBER_INVITED", "成为团队成员")
TEAM_MEMBER_REMOVED("TEAM_MEMBER_REMOVED", "被移出团队")
TEAM_MEMBER_ROLE_CHANGED("TEAM_MEMBER_ROLE_CHANGED", "团队成员角色变更")
```

数据库保存 `value`，前端展示时使用 `text`。使用稳定字符串的好处是调整枚举顺序不会改变数据库含义。

## 4.3 `NotificationCreateCommand`

业务模块不直接拼装数据库实体，而是创建内部命令：

```java
NotificationCreateCommand
```

它包含接收者、操作者、通知类型、标题、正文、业务对象、扩展数据和幂等键。

该对象不是 Controller 入参，前端没有创建系统通知的权限。

## 4.4 `NotificationFactory`

`NotificationFactory` 集中负责通知文案和扩展数据，避免图片模块、团队模块各自重复拼接。

例如图片拒绝通知会生成：

```text
title   = 图片未通过审核
content = 你上传的图片《图片名称》未通过审核，原因：拒绝原因
bizType = PICTURE
bizId   = 图片 ID
```

对应 `data`：

```json
{
  "pictureName": "图片名称",
  "thumbnailUrl": "缩略图地址",
  "reviewStatus": "REJECT",
  "reviewMessage": "拒绝原因"
}
```

团队角色变更通知则保存空间名称、旧角色和新角色。

## 4.5 `UserNotificationVO`

REST 和 WebSocket 最终都使用同一个 `UserNotificationVO`：

```json
{
  "id": "通知ID",
  "type": "PICTURE_REVIEW_PASSED",
  "typeText": "图片审核通过",
  "title": "图片审核通过",
  "content": "你上传的图片《海边》已通过审核",
  "bizType": "PICTURE",
  "bizId": "图片ID",
  "data": {
    "pictureName": "海边",
    "thumbnailUrl": "https://...",
    "reviewStatus": "PASS",
    "reviewMessage": null
  },
  "isRead": false,
  "readTime": null,
  "createTime": "2026-09-13T10:00:00",
  "actor": {
    "id": "管理员ID",
    "userName": "管理员",
    "userAvatar": "https://..."
  }
}
```

项目全局 Jackson 配置会把 Java `Long` 序列化成字符串，避免 JavaScript 对大整数精度处理不正确。

---

## 五、REST 消息中心是如何实现的

## 5.1 Controller 层

`UserNotificationController` 提供四个接口。

### 5.1.1 分页查询

```text
POST /api/notification/list/page
```

请求：

```json
{
  "current": 1,
  "pageSize": 20,
  "type": "PICTURE_REVIEW_PASSED",
  "isRead": 0
}
```

`type` 和 `isRead` 可以不传。每页最多 50 条。

Controller 先调用：

```java
User loginUser = userService.getLoginUser(request);
```

然后将登录用户 ID 传给 Service。请求 DTO 中没有 `recipientId`，因此用户无法通过篡改参数查看其他人的通知。

### 5.1.2 未读数量

```text
GET /api/notification/unread/count
```

后端查询条件相当于：

```sql
recipientId = 当前用户
AND isRead = 0
AND isDelete = 0
```

### 5.1.3 单条已读

```text
POST /api/notification/read
```

请求：

```json
{
  "id": "通知ID"
}
```

更新时同时限制通知 ID、接收者和未读状态：

```text
id = 通知ID
recipientId = 当前用户
isRead = 0
```

只有自己的通知才能修改。已经读过的通知再次调用仍然返回成功，这就是接口幂等性。

### 5.1.4 全部已读

```text
POST /api/notification/read/all
```

后端只更新当前用户的未读通知，并统一设置 `readTime`。

## 5.2 Service 层

`UserNotificationServiceImpl` 负责：

- 校验分页参数和通知类型。
- 强制限定接收用户。
- 按 `createTime DESC, id DESC` 排序。
- 批量加载操作者信息。
- 将 `dataJson` 转换成 `NotificationDataVO`。
- 创建通知并发布本地事务事件。

读取 `dataJson` 时使用异常隔离：某条通知的 JSON 无法解析时，只令这一条的 `data=null`，列表中的其他通知仍能正常返回。

---

## 六、重点案例：管理员审核通过一张图片

下面按照源码真实执行顺序，说明一条图片审核通过通知如何从管理员操作到达用户浏览器。

## 6.1 第一步：管理员调用审核 REST 接口

接口地址：

```text
POST /api/picture/review
```

请求示例：

```json
{
  "id": "190000000000000001",
  "reviewStatus": 1,
  "reviewMessage": "内容合规"
}
```

状态定义：

```text
0 = REVIEWING，待审核
1 = PASS，审核通过
2 = REJECT，审核拒绝
```

`PictureController.doPictureReview` 使用管理员权限注解：

```java
@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
```

普通用户不能调用该接口。Controller 获取管理员登录用户后调用：

```java
pictureService.doPictureReview(pictureReviewRequest, loginUser);
```

## 6.2 第二步：在事务中更新图片

`PictureServiceImpl.doPictureReview` 标记了：

```java
@Transactional(rollbackFor = Exception.class)
```

所以图片状态更新和通知插入属于同一个数据库事务。

Service 先执行以下校验：

1. 请求和管理员不能为空。
2. 图片 ID 必须合法。
3. 新状态只能为 PASS 或 REJECT。
4. REJECT 必须有拒绝原因。
5. 图片必须存在。
6. 图片当前状态必须为 REVIEWING。

接着不是简单调用 `updateById`，而是执行带旧状态条件的更新：

```java
this.lambdaUpdate()
    .eq(Picture::getId, id)
    .eq(Picture::getReviewStatus, PictureReviewStatusEnum.REVIEWING.getValue())
    .set(Picture::getReviewStatus, reviewStatusEnum.getValue())
    .set(Picture::getReviewMessage, reviewMessage)
    .set(Picture::getReviewerId, loginUser.getId())
    .set(Picture::getReviewTime, reviewTime)
    .update();
```

这段条件更新解决并发审核问题。

假设管理员 A 和管理员 B 同时审核同一张图片：

- A 先将状态从 REVIEWING 改成 PASS，更新成功。
- B 再执行时，数据库已经找不到 `id=该图片且状态=REVIEWING` 的行，更新失败。
- B 不会继续创建通知。
- 最终只存在一个审核结果和一条通知。

## 6.3 第三步：构造图片审核通知

图片更新成功后，Service 调用：

```java
notificationFactory.pictureReview(
    oldPicture,
    loginUser,
    reviewStatusEnum,
    reviewMessage,
    reviewTime
)
```

对于 PASS，工厂构造：

```text
recipientId = 图片上传者 ID
actorId     = 审核管理员 ID
type        = PICTURE_REVIEW_PASSED
title       = 图片审核通过
content     = 你上传的图片《名称》已通过审核
bizType     = PICTURE
bizId       = 图片 ID
```

同时保存图片名称、缩略图和审核状态等快照。

## 6.4 第四步：通知写入 MySQL

业务 Service 调用：

```java
userNotificationService.createNotification(command);
```

`UserNotificationServiceImpl.createNotification` 将命令转换为 `UserNotification`：

```java
notification.setRecipientId(command.getRecipientId());
notification.setActorId(command.getActorId());
notification.setType(command.getType().getValue());
notification.setDataJson(JSONUtil.toJsonStr(command.getData()));
notification.setIsRead(0);
```

保存成功后，新通知拥有数据库生成的通知 ID。

因为当前调用处于图片审核事务内，所以：

- 如果图片更新失败，通知不会保存。
- 如果通知插入失败，图片审核也会回滚。
- 数据库中不会出现“图片还是待审核，但已经有通过通知”的不一致状态。

## 6.5 第五步：发布本地事务事件

通知保存后会发布：

```java
new NotificationCreatedEvent(
    notificationId,
    recipientId,
    notificationType,
    createTime
)
```

注意，这里发布的是 Spring 应用内部事件，还不是 RabbitMQ 消息。

`NotificationRabbitPublisher` 的监听方法同时使用：

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
@Async("notificationExecutor")
```

含义分别是：

- `AFTER_COMMIT`：只有数据库事务提交成功后才执行。
- `@Async`：使用独立线程，不阻塞审核接口返回。

如果事务回滚，监听器不会向 RabbitMQ 发布事件。

## 6.6 第六步：发布 RabbitMQ 消息

监听器将本地事件转换为精简的 `NotificationPushEvent`：

```json
{
  "schemaVersion": 1,
  "notificationId": "通知ID",
  "recipientId": "图片上传者ID",
  "notificationType": "PICTURE_REVIEW_PASSED",
  "createdTime": "通知创建时间"
}
```

然后发送到：

```text
visyn.notification.push.exchange
```

RabbitMQ 中不放完整标题、内容和用户信息，原因有三点：

1. MySQL 才是通知的真实数据源。
2. 减小 RabbitMQ 消息体。
3. 避免事件结构包含过多用户资料。

发布时附带以通知 ID 为值的 `CorrelationData`，Confirm 回调可以定位哪条通知没有被 Broker 确认。

RabbitMQ 不可用时，异常会被捕获并记录。因为此时数据库事务已经提交，所以审核接口仍然成功，用户之后通过 REST 仍能看到通知，只是错过本次实时弹出。

## 6.7 第七步：RabbitMQ 广播到每个后端实例

`NotificationRabbitConfig` 创建：

```text
一个持久化 Fanout Exchange
每个实例一个 AnonymousQueue
队列与 Exchange 的 Binding
```

Fanout Exchange 不根据 routing key 筛选，而是把事件复制到所有绑定队列。

假设图片上传者连接在后端实例 B：

```text
Exchange
  ├─ 实例 A 临时队列 → A 消费后发现本机没有连接 → 结束
  ├─ 实例 B 临时队列 → B 发现用户在线 → 查询数据库并推送
  └─ 实例 C 临时队列 → C 消费后发现本机没有连接 → 结束
```

## 6.8 第八步：消费者检查用户是否在线

`NotificationPushConsumer.consume` 收到事件后先校验：

- `schemaVersion` 是否为 1。
- `notificationId` 是否存在。
- `recipientId` 是否存在。

然后调用：

```java
notificationWebSocketHandler.hasActiveSession(recipientId)
```

如果当前实例没有该用户连接，就直接返回，不访问数据库。

如果用户在线，则调用：

```java
userNotificationService.getNotificationVO(notificationId, recipientId)
```

这里同时用通知 ID 和接收者 ID 查询，防止错误事件把其他用户的通知推送出去。

## 6.9 第九步：通过 WebSocket 推送

消费者取得 `UserNotificationVO` 后调用：

```java
notificationWebSocketHandler.pushNotification(recipientId, notification)
```

最终发送给浏览器的数据为：

```json
{
  "event": "NOTIFICATION_CREATED",
  "notification": {
    "id": "通知ID",
    "type": "PICTURE_REVIEW_PASSED",
    "typeText": "图片审核通过",
    "title": "图片审核通过",
    "content": "你上传的图片《海边》已通过审核",
    "bizType": "PICTURE",
    "bizId": "图片ID",
    "data": {
      "pictureName": "海边",
      "thumbnailUrl": "https://...",
      "reviewStatus": "PASS",
      "reviewMessage": null
    },
    "isRead": false,
    "readTime": null,
    "createTime": "2026-09-13T10:00:00"
  }
}
```

此时 WebSocket 只完成推送，不会自动调用已读接口。用户真正点击或查看消息时，前端再决定是否调用 `/api/notification/read`。

---

## 七、图片审核拒绝时有什么不同

审核拒绝仍然走完全相同的事务、RabbitMQ 和 WebSocket 链路，只是：

- 请求 `reviewStatus=2`。
- `reviewMessage` 必填。
- 通知类型为 `PICTURE_REVIEW_REJECTED`。
- 标题为“图片未通过审核”。
- 正文和 `data.reviewMessage` 中包含拒绝原因。

示例：

```json
{
  "id": "190000000000000001",
  "reviewStatus": 2,
  "reviewMessage": "图片包含不清晰水印"
}
```

用户收到的扩展数据：

```json
{
  "pictureName": "海边",
  "reviewStatus": "REJECT",
  "reviewMessage": "图片包含不清晰水印"
}
```

---

## 八、团队空间通知是如何实现的

团队成员相关操作原本由 Controller 直接调用 MyBatis-Plus 保存、删除或更新。现在这些写操作被迁移到 `SpaceUserServiceImpl`，这样成员数据和通知可以进入同一个事务。

## 8.1 添加到团队空间

入口：

```text
POST /api/spaceUser/add
```

处理逻辑：

1. Controller 检查当前操作者是否有成员管理权限。
2. Service 校验目标用户、空间和角色。
3. 确认空间类型是 TEAM。
4. 如果角色为空，默认设置为 `viewer`。
5. 保存 `space_user`。
6. 创建 `TEAM_MEMBER_INVITED` 通知。
7. 事务提交后通过 RabbitMQ 和 WebSocket 推送。

虽然枚举名是 `INVITED`，当前业务含义仍然是“管理员直接将用户加入团队”，没有等待接受的邀请流程。

## 8.2 移出团队空间

入口：

```text
POST /api/spaceUser/delete
```

删除前先读取：

- 空间名称。
- 被移除成员 ID。
- 原角色。

随后删除 `space_user`，并创建 `TEAM_MEMBER_REMOVED` 通知。

为什么要先保存快照？

因为成员关联删除后，用户已经没有该空间权限。通知不能依赖用户再次访问空间才能显示名称。

## 8.3 修改团队角色

入口：

```text
POST /api/spaceUser/edit
```

处理逻辑：

1. 新角色不能为空并且必须合法。
2. 如果新旧角色相同，直接返回，不产生通知。
3. 使用成员 ID 和旧角色进行条件更新。
4. 创建 `TEAM_MEMBER_ROLE_CHANGED` 通知。
5. `dataJson` 保存 `spaceName`、`oldRole` 和 `newRole`。

角色条件更新和图片审核条件更新的思路相同：数据库状态必须仍然等于读取时的旧状态，否则认为已经被其他并发操作修改。

## 8.4 自己操作自己时为什么跳过通知

团队操作中，如果 `operator.id == recipientId`，代码不会创建通知。

例如管理员修改自己的团队角色，如果仍给自己发送“管理员修改了你的角色”，通常没有实际价值。跳过自通知也能减少消息噪音。

---

## 九、WebSocket 连接管理细节

## 9.1 握手鉴权

`NotificationHandshakeInterceptor` 只做登录校验：

```java
User loginUser = userService.getLoginUser(httpServletRequest);
attributes.put("userId", loginUser.getId());
```

未登录时返回 `false`，握手被拒绝。

通知 WebSocket 没有使用图片协作的拦截器，因为图片协作连接要求 `pictureId`，而通知连接只与登录用户相关。

## 9.2 多设备连接

Handler 使用：

```java
ConcurrentHashMap<Long, Set<WebSocketSession>> userSessions
```

Map 的 key 是用户 ID，value 是该用户在当前后端实例上的所有连接。

例如：

```text
用户 1001
  ├─ Chrome 标签页连接
  ├─ Edge 标签页连接
  └─ 另一台设备连接
```

收到新通知时，Handler 会依次向三个连接发送相同消息。

## 9.3 并发发送保护

连接建立后会被包装为：

```java
ConcurrentWebSocketSessionDecorator
```

它用于避免多个线程同时调用同一 Session 的 `sendMessage`，并设置：

- 发送时间限制：10 秒。
- 缓冲区限制：64 KB。

## 9.4 连接清理

以下情况会移除 Session：

- 正常关闭连接。
- 发生传输错误。
- 推送前发现 `isOpen=false`。
- `sendMessage` 抛出异常。

推送采用逐连接异常隔离。一个设备失败后会继续给同一用户的其他设备发送。

---

## 十、前端应该如何组合 REST 和 WebSocket

## 10.1 登录后的推荐顺序

```text
登录成功
  ↓
REST 查询通知第一页
  ↓
REST 查询未读数量
  ↓
建立 WebSocket
  ↓
接收后续实时通知
```

先查 REST 再连接 WebSocket 时，理论上查询与连接之间可能刚好出现一条新消息。因此前端还需要按通知 ID 去重，并可在连接成功后再次刷新未读数量。

## 10.2 简化的前端代码

```javascript
const notificationIds = new Set();
let unreadCount = 0;

async function initializeNotificationCenter() {
  const pageResult = await api.post("/notification/list/page", {
    current: 1,
    pageSize: 20,
  });

  const notifications = pageResult.data.data.records;
  notifications.forEach((item) => notificationIds.add(item.id));

  const unreadResult = await api.get("/notification/unread/count");
  unreadCount = unreadResult.data.data;

  connectNotificationWebSocket();
}

function connectNotificationWebSocket() {
  const protocol = location.protocol === "https:" ? "wss:" : "ws:";
  const socket = new WebSocket(
    `${protocol}//${location.host}/api/ws/notification`
  );

  socket.onmessage = (event) => {
    const message = JSON.parse(event.data);
    if (message.event !== "NOTIFICATION_CREATED") return;

    const notification = message.notification;
    if (notificationIds.has(notification.id)) return;

    notificationIds.add(notification.id);
    // 将通知插入当前列表顶部
    // 如果当前筛选条件不匹配，可以只更新未读数量
    if (!notification.isRead) unreadCount += 1;
  };

  socket.onclose = () => {
    // 使用退避策略重连；重连后重新请求未读数量和必要的消息列表
  };
}
```

## 10.3 已读处理

用户点击一条通知时：

```javascript
await api.post("/notification/read", { id: notification.id });
```

成功后前端本地将 `isRead` 改成 `true`，并减少未读数量。为了避免本地状态漂移，在这些时机应重新查询未读数量：

- 打开消息中心。
- WebSocket 重连成功。
- 浏览器窗口重新获得焦点。
- 执行全部已读后。

## 10.4 通知跳转

- 图片审核通知可以根据 `bizType=PICTURE`、`bizId` 打开图片详情，但目标接口仍需重新鉴权。
- 成员加入、角色变更通知可以尝试进入空间，但空间接口仍需重新鉴权。
- `TEAM_MEMBER_REMOVED` 只展示空间快照，不应继续提供进入该空间的跳转。

---

## 十一、可靠性和失败场景

## 11.1 业务事务失败

结果：

```text
业务数据回滚
通知数据回滚
AFTER_COMMIT 监听器不执行
RabbitMQ 没有事件
WebSocket 没有推送
```

## 11.2 RabbitMQ 不可用

结果：

```text
业务数据已提交
通知数据已提交
异步发布记录错误日志
当前实时提醒丢失
用户仍可通过 REST 查询通知
```

这符合当前设计，因为 RabbitMQ 只负责实时广播，不负责通知持久化。

## 11.3 用户离线

各实例消费者都发现没有本地连接，不执行数据库查询和 WebSocket 推送。通知仍保存在 MySQL，用户下次登录通过 REST 获取。

## 11.4 WebSocket 单连接发送失败

Handler 捕获异常、关闭并移除失败连接，然后继续向其他连接发送。异常不会抛回 RabbitMQ 消费者，因此消息不会无限重试。

## 11.5 RabbitMQ 重复投递

RabbitMQ 按至少一次语义设计时可能出现重复事件。数据库通知 ID 不变，前端必须使用通知 ID 去重：

```javascript
if (notificationIds.has(notification.id)) {
  return;
}
```

## 11.6 为什么没有 Outbox

当前事务提交与 RabbitMQ 发布之间仍存在一个很小的窗口：数据库提交后，如果进程在异步发布前立即崩溃，本次实时事件不会发出。

但通知已经在 MySQL 中，用户仍能通过 REST 查询，所以当前需求允许接受这个窗口。

如果未来要求“每条实时推送事件最终必须投递”，可以增加 Outbox 表和后台重试任务。当前版本没有增加 Outbox，是为了保持系统复杂度与实时提醒的实际重要程度匹配。

---

## 十二、调试和验证方法

## 12.1 检查通知是否落库

```sql
SELECT id,
       recipientId,
       actorId,
       type,
       title,
       bizType,
       bizId,
       isRead,
       createTime
FROM user_notification
WHERE recipientId = 目标用户ID
  AND isDelete = 0
ORDER BY createTime DESC, id DESC;
```

如果数据库有记录但前端没有实时收到，应继续排查 RabbitMQ 和 WebSocket，而不是重复创建通知。

## 12.2 检查 RabbitMQ

进入 RabbitMQ 管理页面后检查：

- Exchange 中是否存在 `visyn.notification.push.exchange`。
- 每个正在运行的后端实例是否有一个 `spring.gen-...` 临时队列。
- 每个临时队列是否绑定到 Exchange。
- 后端日志是否有 confirm nack 或 return。

实例关闭后临时队列自动消失属于正常行为。

## 12.3 检查 WebSocket

浏览器开发者工具的 Network → WS 中检查：

- 是否成功连接 `/api/ws/notification`。
- HTTP 握手是否为 101 Switching Protocols。
- 请求是否携带登录 Cookie。
- Origin 是否包含在允许列表中。
- Frames 中是否收到 `NOTIFICATION_CREATED`。

如果握手返回 401、403 或直接断开，优先检查登录 Session 和 Allowed Origins。

## 12.4 已有自动化测试

消息中心相关测试覆盖：

- 通知内容构造。
- 通知保存和 JSON 序列化。
- 图片审核并发条件更新。
- 团队成员通知。
- 离线用户跳过推送。
- 在线用户推送。
- 同一用户多个连接推送。
- 真实 RabbitMQ Testcontainers 发布、消费和 WebSocket 推送。

相关定向测试共 9 个，已经全部通过。

---

## 十三、源码导航

| 类或文件 | 主要作用 |
| --- | --- |
| `sql/create_table.sql` | `user_notification` 建表语句 |
| `model/entity/UserNotification.java` | 通知数据库实体 |
| `model/enums/NotificationTypeEnum.java` | 通知类型定义 |
| `model/dto/notification/NotificationCreateCommand.java` | 内部通知创建命令 |
| `model/dto/notification/UserNotificationQueryRequest.java` | 前端分页查询 DTO |
| `model/vo/notification/UserNotificationVO.java` | REST 和 WebSocket 通知 VO |
| `model/vo/notification/NotificationDataVO.java` | 通知扩展数据 |
| `controller/UserNotificationController.java` | 消息中心 REST 接口 |
| `service/impl/UserNotificationServiceImpl.java` | 通知持久化、查询和已读操作 |
| `manager/NotificationFactory.java` | 通知内容和幂等键工厂 |
| `service/impl/PictureServiceImpl.java` | 图片审核事务与通知创建 |
| `service/impl/SpaceUserServiceImpl.java` | 团队成员事务与通知创建 |
| `event/NotificationCreatedEvent.java` | 数据库通知创建后的本地事件 |
| `config/NotificationAsyncConfig.java` | RabbitMQ 发布专用有界线程池 |
| `config/NotificationRabbitConfig.java` | Exchange、临时队列、绑定、消息转换和确认回调 |
| `manager/rabbitmq/NotificationRabbitPublisher.java` | 事务提交后异步发布 RabbitMQ |
| `manager/rabbitmq/NotificationPushConsumer.java` | 消费 RabbitMQ 并触发本机推送 |
| `manager/websocket/NotificationHandshakeInterceptor.java` | WebSocket 登录校验 |
| `manager/websocket/NotificationWebSocketHandler.java` | 本机连接管理和实时推送 |
| `manager/websocket/WebSocketConfig.java` | 注册通知 WebSocket 地址和 Origin |

---

## 十四、总结

理解这套消息中心时，可以始终记住下面四句话：

1. **业务 Service 先在同一个事务中修改业务数据并写入通知。**
2. **事务提交后，RabbitMQ 才向所有后端实例广播“新通知”事件。**
3. **只有持有用户本地连接的实例才查询完整通知并通过 WebSocket 推送。**
4. **实时链路出现任何临时故障，前端最终都通过 REST 从 MySQL 恢复。**

因此，REST、RabbitMQ 和 WebSocket 不是互相替代的三种方案，而是消息中心中分别负责可靠查询、跨实例广播和在线实时推送的三个部分。
