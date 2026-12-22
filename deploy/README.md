# MelonHub Docker Swarm 部署

验收环境运行在现有 Docker Swarm。MelonHub 前端入口为服务器的 `5174`，后端 HTTP 为 `18080`，Actuator 为 `18081`。外部和内网入口均由 MelonHub 的 Nginx 按路径分流。FullPower 的五条统一身份接口进入 Netty 8082，其他接口和直接访问 18080 的兼容调用进入 MVC 8080。MySQL 存业务，MongoDB 存运行日志，Redis 用于缓存和限流。

> **现网升级注意**　2026-12-21 的切换保留了已有 Java 服务名 `melonhub_melonhub-backend`，内网别名改为 `melonhub-core`，两组代理都使用完整服务名作为上游。下列栈模板供全新部署，Java 服务键为 `melonhub-core`，使 Docker 自动生成的短名称避开课程入口。禁止直接将新模板覆盖旧栈，避免启动第二个写入方或误将请求发往旧版本。现网先按文末记录核对运行规格。

## V43 和 V44 部署前检查

V43 新增 `console_scope_extra_departments`，已配置的主部门保留在原表。V44 在 `identity_credentials` 增加控制台失败次数及锁定截止时间，现有用户初始为 0 和空值。两次迁移均不修改密码、不批量授予角色。发布前备份并在副本执行 Flyway，核对主部门、附加部门和登录锁定。新旧实例混跑期间旧版本无法执行附加部门检查或统一身份锁定，避免在切换完成前开放这些操作。回滚时保留备份，先核对已使用多部门的范围和锁定状态，再决定是否恢复，避免旧版本按单一部门解释新配置。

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

1. 以 V36 为起点时，先在独立副本确认 MySQL 已应用 V1–V36，通过 V37 至 V41 演练，并核对用户、角色、授权、应用和 API 目录数量。
2. 通过 `MELONHUB_LOG_MONGODB_ENABLED=true` 和独立 Secret 配置日志 MongoDB。日志库不可用时，业务请求仍应成功，日志只降级到应用日志。
3. 部署后核对 `/api/health` 返回 `storage=mysql`、`database=UP`，再用控制台和课程入口复验登录、授权、撤权和审计。
4. Redis 只作为 MySQL 权限缓存与限流计数。停止 Redis 后权限判定必须继续走 MySQL，健康接口显示 `cache=DOWN`，恢复后自动回到缓存。

配置文件和备份仅限部署账户读取。MySQL、Redis 和日志库名称须在相应网络解析。FullPower 的数据库主机使用不带下划线的 DNS 别名，验收环境用 `mysql`，与 `lab_mysql` 指向相同的 Swarm VIP。实测驱动将 `lab_mysql:3306` 整段作为 DNS 名会失败。不要把固定的 VIP 写入配置。

## 发布验证

```bash
docker service ls
curl -fsS http://127.0.0.1:18081/actuator/health
curl -fsSi http://127.0.0.1:5174/api/health
curl -sSi -H 'Origin: http://127.0.0.1:5174' -H 'Content-Type: application/json' -d '{}' http://127.0.0.1:5174/api/auth/console/login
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

全局授权始终生效。检查课程应用、登录权限、全局角色和 API 目录。保留现有课程后端的 MVC 地址，课程服务无需重新部署。通过 MelonHub 两组代理访问的五条高频路径由 FullPower 分流。直连 MVC 仍由原控制器处理。本轮不修改课程系统、操作系统或共享服务。

需要读取课程组织目录的角色按需授予 `ORG_VIEW`。需要读取审计日志的用户同时配置有效 `AV` 映射和明确的审计部门范围。应从课程入口核对业务放行、撤权拒绝、审计写入和查询范围。当前发布状态见 [答辩整改逐项验收记录](../doc/答辩整改验收记录.md)。

在“全局授权 → API 目录”选定课程应用，将 [课程 API 目录导入清单](course-project-mgt-api-catalog.json) 粘贴到增量导入窗口，预览并核对同一路由上的既有稳定标识，再确认导入。清单根据课程参考提交 `9c31266` 的 `@ApiPermission` 入口和教师导入时的身份查询整理，含 19 条操作和 16 个后端权限码。`refreshCourseSummary` 使用源码方法名作为稳定标识，参考 OpenAPI 尚未列出这条路由。`CC` 已在课程权限常量中定义，其课程复制入口在该版本未使用 `@ApiPermission`，由课程业务规则处理。

导入仅维护目录，角色和 API 权限映射由管理员分别配置。按后端权限码校验时，同一权限码下的各条 API 都需要有有效映射。保存 API 时可在表单中维护后端权限码，留空时以稳定标识为准。


### 旧版本对账

仅在仍保有旧表的受保护副本上运行[旧授权盘点](../scripts/preview-legacy-authorization.sql)和[新旧权限差异报告](../scripts/compare-legacy-authorization.sql)。授权数据升级不能将不同部门中的同名角色直接合并。逐项处理授权语义、到期时间、继承、审批复核、归档和数据范围，保留对账记录。V41 已无旧表，不能在已升级的库上运行旧表脚本。

## 请求日志

```bash
docker service logs --since 2m --timestamps -f melonhub_melonhub-backend
```

在浏览器的网络面板获取菜单请求的 `X-Request-Id`，用同一编号对应后端日志。演示路径见 [双系统操作手册](../doc/双系统操作手册.md)。

## 历史业务库迁移和核对

正式环境已经切换到 MySQL。后续发布跳过历史导入。仅在恢复旧备份时，在隔离 V34–V36 副本上用 `scripts/export-mongodb-to-mysql.py backup.gz --import-missing private.sql --reconcile counts.sql` 生成受限文件。先核对表和主键归属，再通过 MySQL 客户端执行 private.sql（禁止 force，任一错误断开回滚），执行 counts.sql，逐表对比源行数、目标行数、相同行数。再执行一次核实没有新增、旧行未被改写。冲突必须人工复核，尤其是审计锚点与角色 ID。演练完成且有可恢复的备份后才可在停写窗口操作正式库。完成后运行签名回填，销毁临时 SQL，核对健康接口、控制台和课程身份。禁止将明文快照导入已加密的库。

## 升级至 V41

1. 在既有库副本完成升级演练。V37 扩展字段，V38 回填用户和全局关系，V39、V40 处理历史关系。保留这些迁移的版本顺序。不要对已验签失败的数据强行重做回填。
2. V41 在 DDL 前检查 13 张待退役表均为空，用户未保留当前部门，规则没有部门条件或非全局标记，新控制台功能编码没有冲突，旧外键唯一可定位。详见 [V41 源码](../backend/src/main/java/com/melonhub/rbac/security/integrity/V41__GlobalRolesOnly.java)。存在记录时中止，保留备份并逐项对账，禁止通过直接清表、删除迁移历史或跳过检查解决。
3. 停止 MelonHub 旧写入方。在受限位置保存数据库完整备份、校验值、服务规格、受保护的密钥引用和应用制品，确认副本可恢复。MySQL DDL 隐式提交，禁止滚动混跑 V40 与 V41 写入方。
4. 保持 AES、HMAC 两组密钥和版本，单副本执行迁移。V41 保留全局授权关系及签名，移除旧存储，迁移控制台四个功能编码和会话撤销订阅。旧整合程序应改用 `user.sessions.revoked`。使用新缓存前缀 `melonhub:rbac2:v41:`，保持两组代理与后端策略一致。
5. 核对用户、全局授予、角色权限、成员关系和课程 API 编码，检查数据库、Redis、控制台登录及授权、课程两种身份。后端通过后按副本逐个更新入口。验证 `/api/health` 和首页静态文件，确认旧路由已撤下。
6. 密钥轮换应另开窗口。密钥由 configtree 读取，AES 与 HMAC 分开。提供当前和上一版本的对应密钥，用单副本开启 `MELONHUB_ROTATE_KEYS`。先验旧签名再轮换，核对签名版本和条数后关闭任务并卸载旧 Secret。

## 历史 V41 与回退

- 2026-12-21 23:54 起按停写流程从 V40 切换。管理节点受限目录 `/root/melonhub-deploy/rbac2-release-20261221` 保存 `pre-v41.sql.gz`、`pre-v41.json`、`before41-*.json`、`live-*.json` 和 `release41.sha256`。服务规格及数据库含敏感信息，不提交到 Git，不随交付包分发。恢复前核对 `sha256sum --check release41.sha256` 和密钥引用。
- 现网复用工作节点的镜像和依赖。`mh-r2-trial6-*` Config 组装经演练的 JDK 17 应用包，启动前核对摘要。外部和内网入口挂载 `mh-r2-web-41` 及 `mh-r2-web-41-start`。保留正在引用及回退用的 Config。以后切换标准镜像时，先在副本校验，再同步处理旧启动参数与挂载，不可只更换镜像。
- 入口 `/healthz` 仅检查 Nginx，`/api/health` 同时检查数据库、缓存和模型。两组代理各两个副本，后端和 Redis 各一个。入口故障优先恢复同版本代理，必要时把代理的 `MELONHUB_BACKEND_STRATEGY` 临时调整到 `structured` 走 8080，保留 FullPower 后端。管理节点内存紧张，后端单副本重启可能短时不可用。
- 如需退至 V40，先停写并另存 V41 增量，核对受影响业务，确认恢复点。将 `pre-v41.sql.gz` 恢复到独立实例并验证，再协调恢复原库、原服务规格和对应密钥，使用与旧程序兼容的全新缓存前缀。核验两种课程身份和控制台后恢复流量，并处理切换后新增数据。不能只回退二进制或直接覆盖尚未备份的新数据。

## V42 控制台权限树升级

1. 先完成 V41。对受保护的 V41 新备份副本执行 `V42__console_menu_actions.sql`。验证 Flyway 确实到达 42，控制台共有 29 个节点，28 个启用。对比用户、用户角色、角色权限签名、员工归属和课程应用映射。核对现有平台恢复管理员的有效范围并验证登录。
2. 使用正式日志切面验证启动和授权目录查询。若采用精简包，保留 `db/migration/` 目录项并核对 Flyway 日志。镜像和前端资源按校验值交付。保持原有加密与签名密钥，切换到新的 `melonhub:rbac2:v42:` 缓存前缀。
3. 停止 MelonHub 写入并确认后端任务退出。保存切换前完整备份、加密配置引用、原服务规格与校验值。单副本完成迁移并验证健康、签名关系与版本后，再分两步发布前端。第一步添加新资源并沿用旧首页，第二步启用新首页，两个版本都包含上一个版本的静态资源。
4. 回退时先停写，另存并核查新增业务数据。使用受保护备份在独立实例完成恢复验证，协调恢复原数据、服务规格和前端。启用与旧程序兼容的新缓存前缀。严禁删除迁移记录后强行重跑或将旧包直接连到新库。

### V42 发布记录

正式环境沿用 FullPower。后端切换为 `mh-r2-v42c-*`，对外前端先发布 `mh-r2-web-42-live`，2026-12-22 16 点完成角色弹窗修正 `mh-r2-web-42u1-live`。内网身份入口配置不变。受限发布目录保存 `pre-v42.sql.gz`、`pre-v42.json`、`before42-*.json` 与 `release42.sha256`。前端补发校验值在 `release42u1.sha256`。上线前在管理节点复核服务版本和摘要。内部备份、服务规格、密钥与生产日志不得进入源码包。

### V42u3 跨应用角色编辑

2026-12-22 19:39（北京时间）完成 MelonHub 前端滚动发布。未更新后端、数据库结构、身份入口或课程服务。先分发新静态资源并保持原首页，再切换至新首页。两个副本均保留上版入口引用的资源。

- 当前前端挂载 `mh-r2-web-42u1-live`、`mh-r2-web-42u3` 和 `mh-r2-web-42u3-live-start`。首项是兼容资源包，检查版本时同时核对启动配置和首页所引用的 `index-DIDJiagy.js`。
- 在受限发布目录用 `sha256sum --check release42u3.sha256` 和 `python3 deploy42u3.py verify` 复核。若此次前端需要回退，在确认仍为本次发布配置后执行 `python3 deploy42u3.py rollback`，恢复旧首页并保留两版资源。该操作只适用于本次前端更新，无需恢复业务库。

## V44 Spring Security 后端更新

2026-12-23（北京时间）将提交 `447f43bd45bc` 发布至正式 FullPower 后端。沿用服务镜像、工作节点和配置挂载方式，新增 Spring Security 依赖随校验过的 Swarm Config 分发。迁移源码与 V44 发布一致，本次只更新 MelonHub 后端。

- 本机隔离 MySQL 回归 Structured 50 项、DDD 50 项、FullPower 51 项全部通过。FullPower 使用项目专用 Redis 验证响应式 HTTP 契约、会话失效和缓存命中。三种独立制品均通过制品检查。
- 正式 Swarm 更新完成，后端 `1/1`，MySQL、MongoDB 和 Redis 均为 `UP`。控制台登录、会话查询和全局角色列表返回 200。匿名管理请求返回 401，旧登录入口返回 410。课程教师与学生登录及各自权限检查正常，测试会话已注销。从运行日志按请求编号核对到响应式控制器记录。
- 管理节点的受限发布目录 `mh-security-447f43bd45bc` 保存发布摘要、前一版服务规格和核验脚本。需回退时，先确认后端仍为这次发布版本，在该目录执行 `python3 release.py rollback`。本次变更可单独回退后端配置并复验健康接口。
