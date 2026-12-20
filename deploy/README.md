# MelonHub Docker Swarm 部署

验收环境运行在现有 Docker Swarm。MelonHub 前端入口为服务器的 `5174`，后端 HTTP 为 `18080`，Actuator 为 `18081`。Nginx 将 `/api/` 和 `/auth/` 转发到 `melonhub-backend:8080`，并使用 Docker 内置 DNS resolver 在运行时解析后端服务名，同时保留浏览器访问的主机和端口。正式后端通过 `melonhub-mongo-private` 网络使用专用 MongoDB 的 `melonhub_formal` 库。2026 年 12 月 20 日，正式 Stack 已部署 `melonhub-redis`，缓存和全局限流已启用。

## 构建镜像

在项目根目录打包应用。

```powershell
mvn -f backend/pom.xml -DskipTests package
npm --prefix frontend ci --ignore-scripts
npm --prefix frontend run build
```

在 Docker 主机上将 `BACKEND_IMAGE` 和 `FRONTEND_IMAGE` 设置为本次发布选定的镜像标签，再构建需要发布的镜像。只发布前端时可以复用当前后端镜像。前端镜像包含生产构建与 `frontend/nginx.conf`。镜像在当前环境由 Swarm 管理节点本地保存，任务若要调度到其他节点，先确保那些节点也能取得对应镜像。

```bash
docker build -t "$BACKEND_IMAGE" backend
docker build -t "$FRONTEND_IMAGE" frontend
```

## 更新服务

服务器部署目录的私有 `.env` 保存 `BACKEND_IMAGE` 和 `FRONTEND_IMAGE` 以及运行配置。新建部署配置用 [env.example](env.example)，每次更新将实际发布的镜像写回私有配置。以 [stack.yml](stack.yml) 为模板重新生成解析后的清单，文件含凭据，保存在部署目录内。

只更新前端时，在管理节点的部署目录保存新 `FRONTEND_IMAGE`，使用以下命令载入配置、刷新解析后的清单并更新该服务。服务器已配置经过同源 API 代理检查的健康探测。

```bash
set -a
. ./.env
set +a
(umask 077 && docker stack config -c stack.yml > stack-resolved.yml)
docker service update --no-resolve-image --image "$FRONTEND_IMAGE" melonhub_melonhub-frontend
```

首次部署或获准更新整个 MelonHub Stack 时，在管理节点的部署目录执行以下命令。现有环境使用共享的 `javaee-proxy` 网络。

```bash
set -a
. ./.env
set +a
docker network inspect javaee-proxy >/dev/null
(umask 077 && docker stack config -c stack.yml > stack-resolved.yml)
docker stack deploy --resolve-image never -c stack.yml melonhub
```

## MongoDB 正式切换

MongoDB 版使用 [mongodb-infrastructure.yml](mongodb-infrastructure.yml) 管理 MelonHub 专用副本集，并使用 [stack-mongodb.yml](stack-mongodb.yml) 更新正式前后端。两个清单分别部署到 `melonhubdb` 和 `melonhub`。数据库服务接入内部加密网络 `melonhub-mongo-private`，使用独立持久卷 `melonhub-mongo-data`。通过 Swarm Secret 挂载副本集密钥、应用连接和初始化凭据。

1. 在目标节点加载验收通过的 MongoDB 镜像并核对摘要。设置 `MONGODB_IMAGE`、`MONGODB_NODE` 和 `MONGODB_REPLICA_SECRET` 后部署 `melonhubdb`。初始化副本集 `melonhub`，成员地址为 `melonhub-mongodb:27017`。在专用库创建应用账户，并限制权限到该库。
2. 按[员工导入步骤](../doc/MongoDB员工数据导入.md)执行导入，逐条核对原始资料、成员关系和角色授予。确认 112 个部门、10,000 名员工、190 名教师和 9,810 名学生。核对教师与学生权限、API 映射和课程系统账号名单。建立 MongoDB 备份，在独立库恢复后重新对账。
3. 在隔离服务启动候选镜像。通过 `MONGODB_URI_SECRET`、`MONGODB_ADMIN_PASSWORD_SECRET`、`MONGODB_IDENTITY_JWT_SECRET`、`MONGODB_SCOPED_ADMIN_PASSWORDS_SECRET` 和 `MONGODB_REDIS_PASSWORD_SECRET` 引用私有配置。管理员密码映射采用以 `部门名称.admin` 和 `软件名称.admin` 为键、独立初始密码为值的 JSON 对象。首次初始化启用 `MELONHUB_IDENTITY_BOOTSTRAP_CONSOLE_ADMIN`。核对 `admin` 的 19 项功能、范围管理员的实际可见范围、课程身份协议和业务调用。随后关掉初始化开关并复测。
4. 保存当前正式服务规格及前后端镜像。以停旧启新的方式部署 `stack-mongodb.yml`，其中 `melonhub-redis` 使用 1 个副本、仅加入 `melonhub-mongo-private` 网络并通过 `melonhub-redis-data` 持久化。通过正式 `5174` 核对 `/api/health` 返回 `storage=mongodb`、`database=UP` 和 `cache=UP`，在系统状态页核对全局限流为全局模式，复测登录、用户分页、权限配置和审计校验。停止 Redis 后确认权限判定仍成功、健康接口保持 HTTP 200 且 `cache=DOWN`，恢复后确认自动回到缓存。通过课程 `18090` 复测教师、学生身份和受保护的业务请求。服务验收失败时回退到保存的前后端规格，保留已产生的 MongoDB 数据和事件供核对。

切换状态和已完成验收见[员工导入记录](../doc/MongoDB员工数据导入.md)。

正式配置在 `/root/melonhub-deploy`。Course1 内存紧张时，当前部署通过私有配置中的 `MELONHUB_JAVA_TOOL_OPTIONS` 为 MelonHub 后端设置 `-Xms48m -Xmx192m -XX:ActiveProcessorCount=2`。按服务依次更新，等待当前服务健康检查通过后再更新下一项。

## 发布验证

```bash
docker service ls
curl -fsS http://127.0.0.1:18081/actuator/health
curl -fsSi http://127.0.0.1:5174/api/health
curl -sSi -H 'Origin: http://127.0.0.1:5174' -H 'Content-Type: application/json' -d '{}' http://127.0.0.1:5174/api/auth/login
```

验收时核对 MelonHub 和课程系统的四个前后端服务均为 `1/1`。前端代理的健康请求应返回 JSON 和 `X-Request-Id`，带同源 `Origin` 的空登录请求应返回 `400` 和 JSON。再通过控制台实际登录并打开用户列表。当前四服务镜像和验证结果见 [验证记录](../doc/验证记录.md)。

课程后端的统一身份地址指向服务器 `18080`。课程页面通过 `18090` 的同源代理访问菜单权限和部门查询。登录与配置核对见 [统一身份联调](../doc/统一身份联调.md)。

### 统一控制台切换

用隔离库完成角色与权限对账、备份正式 MelonHub 库并记录现有镜像后，再执行生产切换。在私有配置中将 `ADMIN_USERNAME` 指向指定的统一管理员 `admin`，通过 `ADMIN_PASSWORD` 提供该统一身份初次切换所需凭据。

首次切换设置 `MELONHUB_IDENTITY_BOOTSTRAP_CONSOLE_ADMIN=true` 和 `MELONHUB_UNIFIED_CONSOLE_ENABLED=true`。两项同时启用才会执行初始化。初始化在同一事务内为指定用户授予统一平台管理角色和管理范围，验证登录、全部管理功能及平台范围，随后停用旧账号并撤销其会话。该初始化适用于未绑定两步验证的指定管理员。验证控制台新登录后，将初始化开关设回 `false`，保留统一控制台开关。统一模式下，启动阶段停止创建或重置旧管理员。

### 统一管理员恢复

1. 管理员角色授予遗失、设有期限或已到期时，在受控变更窗口暂停写入，使用指定管理员的现有统一凭据执行一次初始化。`platform.superadmin` 需要处于启用状态，权限来自控制台应用，且角色没有继承关系。初始化会恢复无期限授予和平台范围，并验证正常登录与全部管理功能。
2. 从控制台使用指定身份登录，核对 `/api/auth/console/me` 及授权管理入口，保存相应请求编号。随后关闭初始化开关并再次验证登录。授权与范围的恢复可通过 `GLOBAL_ROLE_GRANTED` 和 `UNIFIED_CONSOLE_SCOPE_CHANGED` 事件追查。
3. 控制台权限树、种子角色或管理员凭据异常时，先使用仍可正常登录且具备相应权限的统一管理员检查和修正。管理员已绑定两步验证时继续使用其现有验证器完成登录。若已无可用的统一管理员，通过获准备份在独立库恢复最后可用的配置，复核登录、授权差异和变更记录后，按下方回退交接流程实施。初始化验收失败会回滚事务。

### 课程系统接入

课程系统启用 `MELONHUB_IDENTITY_COURSE_GLOBAL_ENABLED` 前，先复核课程角色、登录权限和 API 目录映射。课程参考源码 `9c31266` 需要应用 [后端权限补丁](course-project-mgt-api-authorities.patch) 和 [审计写入补丁](course-project-mgt-audit-api-key.patch)。在课程服务私有环境配置 `IDENTITY_AUDIT_API_KEY`，值为课程应用的 API Key。课程后端只在提交审计时加上该请求头。

课程仓库 `138230b` 同时提供单体和 FullPower 微服务版。微服务验收入口为 API Gateway 的 `/api/login`、`/api/me`、`/api/terms` 和 `/api/audit-logs`，部署前端也通过 `/api` 代理到网关。两种运行方式都使用 `course-project-management` 受众。微服务构建前应用 [公共身份客户端补丁](course-project-mgt-microsrv-identity.patch)，并在发出审计写入的业务服务私有环境配置 `IDENTITY_AUDIT_API_KEY`。按课程仓库自己的部署说明管理课程服务和数据库。

需要读取课程组织目录的角色按需授予 `ORG_VIEW`。需要读取审计日志的用户同时配置有效 `AV` 映射和明确的审计部门范围。应从课程入口核对业务放行、撤权拒绝、审计写入和查询范围。当前发布状态见 [答辩整改逐项验收记录](../doc/答辩整改验收记录.md)。

在“统一授权 → API 目录”选定课程应用，将 [课程 API 目录导入清单](course-project-mgt-api-catalog.json) 粘贴到增量导入窗口，预览并核对同一路由上的既有稳定标识，再确认导入。清单根据课程参考提交 `9c31266` 的 `@ApiPermission` 入口和教师导入时的身份查询整理，含 19 条操作和 16 个后端权限码。`refreshCourseSummary` 使用源码方法名作为稳定标识，参考 OpenAPI 尚未列出这条路由。`CC` 已在课程权限常量中定义，其课程复制入口在该版本未使用 `@ApiPermission`，由课程业务规则处理。

导入仅维护目录，角色和 API 权限映射由管理员分别配置。按后端权限码校验时，同一权限码下的各条 API 都需要有有效映射。保存 API 时可在表单中维护后端权限码，留空时以稳定标识为准。

### 存量对账与回退交接

1. 由获准的只读连接在 MelonHub schema 运行 [存量授权盘点](../scripts/preview-legacy-authorization.sql)。报告按同一时间截点记录旧角色、部门与应用、继承边、权限、用户授予及期限、有效权限和旧管理员范围。结果放在受控位置。用于预演的隔离库同样运行一次，逐应用检查权限语义及数据范围。
2. 使用正式备份的隔离副本演练切换。运行 [新旧权限差异报告](../scripts/compare-legacy-authorization.sql)，按用户与应用比较兼容授权和全局授权的权限码。旧侧独有项带原部门 ID，新侧独有项标出权限节点类型。给每项差异填写原因，并按业务契约另行核对期限、同码的含义、部门数据范围、菜单和 API 实际判定。需要业务确认的记录保留旧兼容入口，等差异签认后再切目标应用。旧管理员身份按用户决定重新授予，旧账号范围只用于交接盘点。
3. 正式切换窗口先暂停相关写入，保存 MelonHub 数据库备份、已部署的前后端镜像标识和私有运行配置版本。确认备份可在独立库恢复。切换后用真实入口核对新管理员功能、旧会话被拒绝、课程授权与审计、每个应用的拒绝结果，并记录对应 `X-Request-Id`。验证通过后恢复写入。
4. 核对失败时暂停相关写入并保留切换后数据库的独立备份。将切换前备份恢复到另一套 MelonHub 专用库，使用此前的镜像和配置验证登录、授权、历史及审计。逐项核对窗口内新增或变更的用户、角色、授予和审计。能在旧模型表达的授权经确认后重放；只能用全局关系表达的记录保留于隔离副本，交由业务负责人处置。核对通过后才将入口切回并恢复写入。

2026 年 12 月 14 日，已对正式库执行盘点、备份和独立恢复复演，正式 MelonHub 迁移至 V34 并启用统一控制台。课程单体继续使用兼容授权，课程全局授权和正式员工导入需完成差异签认。课程微服务版已通过隔离网关联调。详见[答辩整改验收记录](../doc/答辩整改验收记录.md)。

## 请求日志

```bash
docker service logs --since 2m --timestamps -f melonhub_melonhub-backend
```

在浏览器的网络面板获取菜单请求的 `X-Request-Id`，用同一编号对应后端日志。演示路径见 [双系统操作手册](../doc/双系统操作手册.md#4-菜单请求日志演示)。
