# MelonHub Docker Swarm 部署

验收环境运行在现有 Docker Swarm。MelonHub 前端入口为服务器的 `5174`，后端 HTTP 为 `18080`，Actuator 为 `18081`。Nginx 将 `/api/` 和 `/auth/` 转发到 `melonhub-backend:8080`，并使用 Docker 内置 DNS resolver 在运行时解析后端服务名，同时保留浏览器访问的主机和端口。正式后端使用 MySQL 业务库，MongoDB 仅作为独立运行日志库。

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

## MySQL 业务库与 MongoDB 日志库

正式业务数据只连接 `CLOUD_DB_*` 指定的 MySQL schema。MongoDB 日志库使用独立的 `MELONHUB_LOG_MONGODB_URI`，数据库名为 `melonhub_log`，与业务库凭据和网络隔离。

1. 先在独立副本确认 MySQL 已应用 V1–V36，并核对用户、角色、授权、应用和 API 目录数量。
2. 通过 `MELONHUB_LOG_MONGODB_ENABLED=true` 和独立 Secret 配置日志 MongoDB。日志库不可用时，业务请求仍应成功，日志只降级到应用日志。
3. 部署后核对 `/api/health` 返回 `storage=mysql`、`database=UP`，再用控制台和课程入口复验登录、授权、撤权和审计。
4. Redis 只作为 MySQL 权限缓存与限流计数。停止 Redis 后权限判定必须继续走 MySQL，健康接口显示 `cache=DOWN`，恢复后自动回到缓存。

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

## 历史业务库迁移和核对

正式环境已经切换到 MySQL。后续发布跳过历史导入。仅在恢复旧备份时，在隔离 V34–V36 副本上用 `scripts/export-mongodb-to-mysql.py backup.gz --import-missing private.sql --reconcile counts.sql` 生成受限文件。先核对表和主键归属，再通过 MySQL 客户端执行 private.sql（禁止 force，任一错误断开回滚），执行 counts.sql，逐表对比源行数、目标行数、相同行数。再执行一次核实没有新增、旧行未被改写。冲突必须人工复核，尤其是审计锚点与角色 ID。演练完成且有可恢复的备份后才可在停写窗口操作正式库。完成后运行签名回填，销毁临时 SQL，核对健康接口、控制台和课程身份。禁止将明文快照导入已加密的库。

## V37、V38 安全迁移

先停旧写入方并备份 MySQL，在同版本副本用单副本演练。V37 扩容，V38 由 Spring 注入 Flyway 的 Java 迁移分批加密签名。验证前后表计数、用户密文和角色签名，清空本应用旧缓存或切换前缀，再放流。旧程序无法读密文，回滚必须恢复对应备份与密钥。密钥由 configtree 读取，AES 和 HMAC 必须分开，禁止提交实际值。轮换时先配置新版本、新密钥与上一版三项配置，单副本启用 MELONHUB_ROTATE_KEYS，异步任务先验旧签名再轮换。核对全部签名版本和计数后关闭任务并卸载旧 Secret。多副本不可混跑不同当前版本。
