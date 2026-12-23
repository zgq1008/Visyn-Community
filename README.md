# Visyn

Visyn 是一个图片管理与团队协作平台。用户可以上传和检索图片、创建个人或团队空间，并通过 WebSocket 协同编辑。前端使用 Vue 3，服务端使用 Spring Boot 3 和 Java 17。

## 快速开始

准备好支持 Linux 容器的 Docker 和 Docker Compose v2，以及自己的腾讯云 COS 存储桶。图片上传会调用 COS 数据万象处理图片，浏览器需要能通过 HTTPS 读取生成的图片。

### 1. 创建自己的环境文件

```sh
git clone https://github.com/zgq1008/Visyn-Community.git
cd Visyn-Community
cp .env.example .env
```

Windows PowerShell 中可用 `Copy-Item .env.example .env` 完成最后一步。打开根目录的 `.env`，填写以下变量。

| 变量 | 填写内容 |
| --- | --- |
| `MYSQL_ROOT_PASSWORD`、`VISYN_DB_PASSWORD`、`VISYN_REDIS_PASSWORD`、`VISYN_RABBITMQ_PASSWORD` | 为四个账号分别生成密码。可用密码管理器，或为每项运行一次 `openssl rand -hex 24`。 |
| `VISYN_COS_REGION`、`VISYN_COS_BUCKET` | COS 地域标识（如 `ap-shanghai`）和含 APPID 的完整存储桶名。 |
| `VISYN_COS_HOST` | 浏览器读取图片使用的 HTTPS 地址，如 `https://<bucket>.cos.<region>.myqcloud.com`，只填源地址。 |
| `VISYN_COS_SECRET_ID`、`VISYN_COS_SECRET_KEY` | 有权在该桶读写、删除对象并处理图片的腾讯云子账号密钥。 |
| `VISYN_ALIYUN_AI_API_KEY` | 可选。启用阿里云 DashScope 扩图时填写。 |

`.env` 仅保存在部署机器上。Compose 从该文件读取变量，再按服务注入容器。前端只使用同源的 `/api`，云密钥由后端读取。

### 2. 启动并验证

在仓库根目录运行以下命令。首次启动会构建前后端镜像，在空 MySQL 卷中创建五张业务表，并等待后端健康接口可访问。

```sh
docker compose --env-file .env up -d --build --wait
docker compose ps
```

打开 [Visyn 首页](http://localhost:8080)，注册自己的账号。访问 [健康检查](http://localhost:8080/api/health) 应能看到 `"code":0` 和 `"data":"ok"`。登录后可在个人空间上传一张图片，验证 COS 的写入、图片处理和浏览器读取权限。

默认只有 Web 入口映射到本机的 8080 端口。改变端口时，请同步设置 `VISYN_HTTP_PORT` 和 `VISYN_PUBLIC_ORIGIN`。通过同机 HTTPS 反向代理对外提供服务时，将代理指向该端口，开启 WebSocket 转发，把 `VISYN_PUBLIC_ORIGIN` 设为浏览器使用的完整源地址（如 `https://gallery.example.com`），并设置 `VISYN_COOKIE_SECURE=true`。

### 3. 日常运行

```sh
docker compose logs --tail=100 backend web
docker compose down
docker compose up -d --wait
```

MySQL、Redis 和 RabbitMQ 使用命名卷。`down` 保留卷，`down -v` 会删除其中的数据。MySQL 和 RabbitMQ 仅在空卷上按环境文件建立初始账号，修改已有实例的密码时，需要同步修改服务内的账号和 `.env`。修改应用配置后再次运行 `docker compose up -d --wait`。

### 可选：Google 以图搜图

启用 Google Cloud Vision API，将自己的服务账号 JSON 保存在 `secrets/google-credentials.json`。在根目录创建 `compose.override.yaml`，只读挂载凭据，并确保后端容器用户（UID 10001）可以读取该文件。

```yaml
services:
  backend:
    environment:
      GOOGLE_APPLICATION_CREDENTIALS: /run/secrets/google-credentials.json
    volumes:
      - ./secrets/google-credentials.json:/run/secrets/google-credentials.json:ro
```

重新运行 `docker compose up -d --wait` 即可加载。Git 忽略 `.env`、`secrets/` 和本地 Compose 覆盖文件。

## 许可证

项目使用 [MIT 许可证](LICENSE)。
