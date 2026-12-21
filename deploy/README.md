# MelonHub Docker Swarm 部署

验收环境运行在现有 Docker Swarm。MelonHub 前端入口为服务器的 `5174`，后端 HTTP 为 `18080`，Actuator 为 `18081`。外部和内网入口均由 MelonHub 的 Nginx 按路径分流。FullPower 的五条统一身份接口进入 Netty 8082，其他接口和直接访问 18080 的兼容调用进入 MVC 8080。MySQL 存业务，MongoDB 存运行日志，Redis 用于缓存和限流。

> **现网升级注意**　2026-12-21 的切换保留了已有 Java 服务名 `melonhub_melonhub-backend`，内网别名改为 `melonhub-core`，两组代理都使用完整服务名作为上游。下列栈模板供全新部署，Java 服务键为 `melonhub-core`，使 Docker 自动生成的短名称避开课程入口。禁止直接将新模板覆盖旧栈，避免启动第二个写入方或误将请求发往旧版本。现网先按文末记录核对运行规格。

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

以标准镜像新建的栈中，更新前端镜像时同步刷新内网入口。先检查 docker service inspect 中的入口命令和 Config 挂载，下面的命令只适用于无额外启动覆盖的标准镜像。

```bash
set -a
. ./.env
set +a
(umask 077 && docker stack config -c stack.yml > stack-resolved.yml)
docker service update --no-resolve-image --image "$FRONTEND_IMAGE" melonhub_melonhub-frontend
docker service update --no-resolve-image --image "$FRONTEND_IMAGE" melonhub_identity-edge
```

全新部署时，在管理节点的部署目录执行以下命令。现有环境使用共享的 `javaee-proxy` 网络。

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

1. 以 V36 为起点时，先在独立副本确认 MySQL 已应用 V1–V36，通过 V37 至 V40 演练，并核对用户、角色、授权、应用和 API 目录数量。
2. 通过 `MELONHUB_LOG_MONGODB_ENABLED=true` 和独立 Secret 配置日志 MongoDB。日志库不可用时，业务请求仍应成功，日志只降级到应用日志。
3. 部署后核对 `/api/health` 返回 `storage=mysql`、`database=UP`，再用控制台和课程入口复验登录、授权、撤权和审计。
4. Redis 只作为 MySQL 权限缓存与限流计数。停止 Redis 后权限判定必须继续走 MySQL，健康接口显示 `cache=DOWN`，恢复后自动回到缓存。

配置文件和备份仅限部署账户读取。MySQL、Redis 和日志库名称须在相应网络解析。FullPower 的数据库主机使用不带下划线的 DNS 别名，验收环境用 `mysql`，与 `lab_mysql` 指向相同的 Swarm VIP。实测驱动将 `lab_mysql:3306` 整段作为 DNS 名会失败。不要把固定的 VIP 写入配置。

## 发布验证

```bash
docker service ls
curl -fsS http://127.0.0.1:18081/actuator/health
curl -fsSi http://127.0.0.1:5174/api/health
curl -sSi -H 'Origin: http://127.0.0.1:5174' -H 'Content-Type: application/json' -d '{}' http://127.0.0.1:5174/api/auth/login
```

核对 MelonHub 后端、Redis 和日志库各 1 个副本，外部和内网入口默认各 2 个副本。每组入口分散到不同工作节点，滚动时需留一个可用工作节点。只有一个工作节点的开发环境将两个入口副本数分别设为 1 并预留滚动容量。前端代理的健康请求应返回 JSON 和 `X-Request-Id`，带同源 `Origin` 的空登录请求应返回 `400` 和 JSON。再通过控制台实际登录并打开用户列表。当前四服务镜像和验证结果见 [验证记录](../doc/验证记录.md)。

课程后端沿用 `http://melonhub-backend:8080`，该别名在 javaee-proxy 由 MelonHub 的 identity-edge 独占。课程页面通过 `18090` 的同源代理访问菜单权限和部门查询。登录与配置核对见 [统一身份联调](../doc/统一身份联调.md)。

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

## V37 至 V40 安全迁移

先停旧写入方并备份 MySQL，在同版本副本用单副本演练。V37 扩容，V38 由 Spring 注入 Flyway 的 Java 迁移分批加密签名。V39 为部门隔离域两种关系增加签名列，V40 按复合键回填并核对计数。已有隔离域数据的部署必须停止旧写入方，避免出现未签名记录。禁止通过重新执行初始回填来修复验签失败。验证前后表计数、用户密文和角色签名，清空本应用旧缓存或切换前缀，再放流。旧程序无法读密文，回滚必须恢复对应备份与密钥。密钥由 configtree 读取，AES 和 HMAC 必须分开，禁止提交实际值。轮换时先配置新版本、新密钥与上一版三项配置，单副本启用 MELONHUB_ROTATE_KEYS，异步任务先验旧签名再轮换。核对全部签名版本和计数后关闭任务并卸载旧 Secret。多副本不可混跑不同当前版本。

## 现网 V40 发布与恢复

缓存前缀中 v38 表示当前缓存格式。V39、V40 仅为原本为空的隔离域关联表增加签名，正式服务保留现有缓存命名。若从有旧授权的环境升级，放流前需更换前缀，避免使用未经验签的旧缓存。

- 管理节点的受限目录 `/root/melonhub-deploy/rbac2-release-20261221` 保存停写时的 `stopwrite.sql.gz`、`freeze-counts.json`、升级前的 V38 备份 `pre-v40.sql.gz`、切换前规格和 `live-*.json`。按 Secret 引用独立保管密钥。库快照和服务规格都含敏感内容，禁止上传至 Git。
- 本次复用工作节点上的后端镜像及原依赖，采用 JDK 17 编译的类文件，通过 `mh-r2-trial4-*` Config 分块挂载经演练的应用包，启动脚本在临时目录合并并核对 SHA-256。两个 Nginx 入口共用 `mh-r2-web-21` 和 `mh-r2-web-21-start`，校验包后解压并验证配置。运行中不能删除这些 Config。切回标准不可变镜像时，在副本验证等价后，须同时替换镜像、清除旧 EntryPoint、Args 覆盖和对应 Config 挂载。
- 前端 `/healthz` 只验证 Nginx，外部检查 `/api/health` 另看 database、cache 和 model。现网 Java 探针检查数据库，间隔 12 秒，连续 6 次失败才重启。新栈采用 Actuator liveness。三项应用服务退出都会延迟再试，不设置尝试次数上限。跨版本迁移先停写，健康失败暂停更新，禁止自动回到读不懂密文的程序。
- V40 同库的入口故障先恢复上一次可用的代理规格，可以暂时将两组入口的 MELONHUB_BACKEND_STRATEGY 调到 structured 走 8080。Java 仍使用 FullPower。恢复后用真实会话检查三种身份，核对 ReactiveIdentityHandler、Redis 和 MySQL。
- 必须退回 V36 时，先隔离入口与全部写入，保存故障库和切换后新增记录，在独立库验证停写备份与原版本。评估增量补录和数据损失，再恢复匹配的库、密钥和服务规格，切换缓存前缀。禁止单独回滚二进制或覆盖未经保存的新数据。
- 仍有单个 Java 副本、共享 MySQL、单节点 Redis 和节点资源瓶颈。入口冗余不覆盖这些故障。排障时按同一时间窗比对外网、入口、Java、数据库以及节点内存压力，避免在管理节点再启动副本数据库。

### 复查间歇中断

从用户网络运行 `python scripts/probe-melonhub.py http://服务器地址:5174 --count 60`。同一时间在管理节点使用同一脚本检查 `http://127.0.0.1:5174`。输出仅含 UTC 时间、路径、状态和毫秒数。退出码 0 为全部正常，1 表示仅缓存降级或关闭，2 表示入口或业务未就绪。只有外网异常时优先核对网络路径，两端的 /healthz 都成功而 /api/health 失败时检查 Java 日志与数据库。记录单次故障时保留时间与请求编号，避免记录登录正文和令牌。

### 长时间空闲后的登录

空闲期间网络可能先于数据库关闭连接。FullPower 每次借用 R2DBC 连接先做远程校验，验证上限 1 秒，失败时仅额外尝试取一次连接。连接空闲上限 90 秒，后台每 30 秒检查，最长寿命 12 分钟。重新借用发生在执行 SQL 之前。禁止为消除 503 自动重放已提交的写事务。若再次出现问题，用请求编号比对两组入口与 MySQL 驱动日志，分别确认解析失败、借用失败或业务中断。
