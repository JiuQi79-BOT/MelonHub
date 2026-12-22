# MelonHub 统一身份与权限平台

MelonHub 以 **全局 RBAC2** 管理用户能执行的功能。用户在平台上只需授予一次全局角色，同一角色可以包含多个应用的权限。部门只管理组织关系和数据范围。调岗、加入新部门或退出最后一个部门都不改变角色和登录状态。

![全局授权模型](doc/uml/domain-model.svg)

## 当前分支 V44

MelonHub 控制台也作为应用 `melonhub-console` 参与全局授权。打开「全局授权 → 应用权限树」查看内置菜单和按钮，在「全局角色」中按应用勾选，点击「权限预览」核对直接授权、角色继承与自动推导项，保存后再到「用户角色」为统一用户分配角色并设置管理范围。平台 API 目录从真实接口声明生成，课程应用仍维护自己的权限与 API 映射。见[双系统操作手册](doc/双系统操作手册.md)。

| 能力 | 实现 |
|---|---|
| 授权与约束 | 用户与角色、角色与权限均支持基数、互斥、有向共现。全局角色可继承，按应用解析权限树和 API 目录 |
| 安全 | Spring Security 无状态过滤链保护 MVC 控制台、应用 API 及 FullPower 响应式身份查询，BCrypt 校验口令，AES-GCM 保护姓名和电话，HMAC-SHA256 验证用户及两类授权关系 |
| 数据与日志 | MySQL、Spring Data JPA 与 Flyway 管理业务数据，Spring Data MongoDB 保存月度运行日志。Spring Cache 与 Redis 加速热读 |
| 三套后端 | `MELONHUB_BACKEND_STRATEGY=structured`、`ddd` 或 `fullpower`。三套通过 Spring MVC 提供相同业务契约。FullPower 另有 WebFlux 和 Spring Data R2DBC 身份入口 |
| 控制台与接入 | Vue 3、TypeScript、Ant Design Vue，统一控制台登录。Java SDK 2 直接使用用户访问令牌和目标应用 |

控制台统一用户通过 `POST /api/auth/console/login` 登录，支持多个管理部门。密码与动态口令错误按账号累计，默认连续失败 5 次锁定控制台 15 分钟，课程端登录独立。

**已有库升级** 请先看[部署与回退](deploy/README.md)。V41 将移除旧授权存储。迁移会在发现待退役数据或部门规则时停止，禁止清表绕过。用副本完成核对，停写和备份后再切换。旧应用包和 V41 数据库不能混用。

**接入变更** 管理端统一使用 `/api/admin/authorization`。业务端从 `/auth/login` 获取令牌，按应用读取身份及权限，取消按部门切换的授权流程。SDK 1.x 客户端需要接入 [SDK 2](sdk/java/README.md)。课程应用保留原身份、权限编码和接口目录。

## 独立运行与验收

使用 `structured`、`ddd` 或 `fullpower` Maven profile 可独立构建一个后端。每份单策略 JAR 都可在没有另外两个实现的环境启动，只有 FullPower 包含响应式高频入口。详见[独立打包与七大设计原则](doc/ARCHITECTURE.md#principles)。

从[需求规格第 1 节](doc/requirements.md)查看外部应用、权限树、继承和互斥的验收场景。[真实页面演练](scripts/verify-rbac-ui.py)会向本机空白演练环境写入数据，使用方法与结果见[验证记录](doc/验证记录.md)。

[需求追踪矩阵](doc/需求追踪矩阵.md#逐项用例)列出每项操作的正常、边界与拒绝结果。按[复验步骤](doc/需求与验收对照.md#复验当前需求)准备测试库并运行三套测试，再用 `python scripts/verify-requirements.py --reports ... --frontend` 逐套核对报告。省略报告目录时只检查源文件及需求引用。

## 文档

- **[业务术语表](CONTEXT.md)**：MelonHub 领域与平台核心术语及边界定义。
- **[需求文档（R1–R40）](doc/requirements.md)**：按现行代码整理的功能/非功能需求、验收标准、测试场景与执行范围对照表及历史演进裁决。
- **[项目使用说明书](doc/使用说明书.md)**：启停、控制台各页面、从零建立授权链、常见问题。
- [本地 Docker 运行说明](doc/本地Docker运行.md)：MySQL 与 Redis 容器、`.env` 配置、排查。
- [Docker Swarm 部署](deploy/README.md)：服务器镜像构建、Stack 配置和联调端口。
- [接口说明](doc/API.md)：业务 API、Webhook、管理 API、错误码、限流和监控。
- [架构说明](doc/ARCHITECTURE.md)：权限模型、缓存失效协议、授权治理、高峰保护、信任边界。
- [验证记录](doc/验证记录.md)：测试、端到端、双实例、浏览器检查以及历史压测与故障演练结果。
- [Java SDK 说明](sdk/java/README.md)：业务后端接入客户端、Spring Boot 注解与 Webhook 验签。
- [统一身份联调说明](doc/统一身份联调.md)：课程登录、组织目录、审计范围及安全初始化。
- [需求与验收对照](doc/需求与验收对照.md)
- [统一身份与授权模型改造基线](doc/统一身份与授权模型改造基线.md)
- [答辩整改逐项验收记录](doc/答辩整改验收记录.md)
- [MongoDB 员工数据导入](doc/MongoDB员工数据导入.md)
- [双系统操作手册](doc/双系统操作手册.md)
- [领域模型总图](doc/uml/domain-model.svg)及[后端 UML 与代码导读](doc/后端UML与代码导读.md)
- [结构化、DDD、满血模型和函数式设计比较](doc/四种后端设计比较.md)
- [课程权限接入核对](doc/课程权限接入核对.md)：老师课程系统实际运行镜像、身份客户端及操作权限调用边界。

## 本机开发

1. 启动 Docker Desktop。
2. 按 [本地 Docker 运行说明](doc/本地Docker运行.md) 配置根目录 `.env`，显式选用 `local`。本机需要 Redis 调试时，再配置专用容器和随机密码。
3. 双击 [start-all.cmd](start-all.cmd) 启动本机前后端和所选依赖。
4. 访问 `http://127.0.0.1:5174`，使用所选数据库中的统一管理员凭据。首次运行空库时，按[统一控制台初始化步骤](deploy/README.md#统一控制台切换)设置初始账号。
5. 双击 [stop-all.cmd](stop-all.cmd) 停止本项目服务和专用 Redis，保留共享 MySQL 和其他程序。

命令行可执行 `./scripts/start-all.ps1 -NoBrowser` 和 `./scripts/stop-all.ps1`。前端固定 5174、后端固定 8080，端口被其他程序占用时明确报错，不自动切换。启动器会复用健康实例，源码或配置更新后先停再启；`-Rebuild` 可强制打包后端。后台日志在 `.local/logs/`。

## 在 IDEA 中运行

1. 打开项目根目录，导入根目录 `pom.xml`，SDK 选择已安装的 Java 17 或兼容 JDK。
2. 首次运行执行 `npm --prefix frontend ci --ignore-scripts`（原因见 [本地 Docker 运行说明](doc/本地Docker运行.md)）。
3. 确保所选 MySQL 在运行。仅在启用本机缓存时启动本项目 Redis。
4. 选择 **MelonHub Backend**、**MelonHub Frontend**，或支持 npm 的 IDEA 用 **MelonHub Stack** 同时启动；在 Run/Debug 面板停止或重启。
5. **MelonHub Tests** 使用 `TEST_DB_TARGET` 选择的独立测试库。

共享运行配置位于 `.run/`，不含密码。应用从根目录或 backend 工作目录加载 `.env`，已有进程环境变量优先。无法识别路径的 IDEA 实例请在 Run/Debug 面板管理，避免重复占用 8080。IDEA 图形界面启动按钮尚未实测。Java SDK `sdk/java` 是独立 Maven 工程，不在根 `pom.xml` 聚合中，需要时单独导入。

## 数据库

- 正式库 `melonhub_rbac`，独立测试库 `melonhub_rbac_test`，`utf8mb4` / `utf8mb4_unicode_ci`，连接强制 TLS。
- 本分支迁移到 V44。V44 保存统一用户的控制台登录失败次数与锁定时间。V43 保存附加管理部门。V42 保留原权限编号，整理平台菜单和操作。V1–V40 是历史升级路径，V41 检查并移除旧表和当前部门字段，迁移控制台功能码。
- 不重新初始化已有 MySQL，不执行实验初始化 SQL，不修改其他应用的数据；`SEED_DEMO=false`，空库通过控制台创建数据。
- 启动保护在 Flyway 前核对所选主机、端口、固定库名和 TLS，错误配置直接停止，不自动切换环境；`local` 只允许回环地址。
- 选择 `cloud` 时连接已有华为云 Swarm 中的 MySQL 9.2.0，字段见 `.env.example` 的 `CLOUD_DB_*`、`SWARM_*`；`./scripts/check-cloud-database.ps1` 只读检查云端。

## 命令与验证

```powershell
./scripts/test-backend.ps1
npm --prefix frontend test
npm --prefix frontend run build
mvn -f sdk/java/pom.xml -B -ntp test
Invoke-RestMethod http://127.0.0.1:8080/api/health
```

当次三策略、SDK、前端、迁移和双系统验收证据见[验证记录](doc/验证记录.md)。

测试脚本与 IDEA JUnit 只允许所选入口的 `melonhub_rbac_test`，错误目标直接失败；测试业务数据随事务回滚或在用例结束时清理。

## 目录

| 路径 | 职责 |
| --- | --- |
| `backend/.../controller` | HTTP 路由：控制台、授权治理、管理员账号、登录与健康、业务 API |
| `backend/.../service` | RBAC2 约束、角色层级、事务、应用权限计算、认证与两步验证、授权治理、Webhook、审计哈希链、定时清理 |
| `backend/.../dao`、`entity`、`repository` | JPA 实体、查询、持久化与数据库锁 |
| `backend/.../cache` | Redis 权限缓存与失效协议 |
| `backend/.../security` | 统一鉴权、全局与实例内限流、TOTP、管理员权限、凭据生成与哈希 |
| `backend/.../dto`、`exception`、`config` | 请求校验、统一错误、数据库目标保护与 Redis 配置 |
| `backend/src/main/resources/db/migration` | SQL 迁移与 Java V38、V40、V41 共同执行。正式环境版本见 [验证记录](doc/验证记录.md)，隔离升级与还原见 [答辩整改验收记录](doc/答辩整改验收记录.md) |
| `frontend/src` | 控制台页面、共享组件、主题、状态与请求封装 |
| `sdk/java` | Java 业务侧 SDK（独立 Maven 工程） |
| `scripts` | 一键启停、Redis 容器管理、测试与云端检查 |
| `doc` | 中文文档 |

`.local`、`output`、`target`、`dist`、`node_modules` 为忽略的工具环境、验证产物或构建产物。


## 关键约定

- 平台角色编码全局唯一。应用的权限码、登录入口和 API 映射按应用独立维护。授权人员变更后要验证受影响的所有应用。
- 应用密钥只存放在可信后端。业务系统在执行受保护操作前核查权限及具体资源的归属，不能因缓存故障、映射缺失或网络异常放行。
- Webhook 先验签再去重。通知只用于刷新状态。缓存键按环境与版本区分，禁止对共享 Redis 整库清空。
- 历史过程材料只供追溯。新增代码以 V44 的[权限边界](doc/ARCHITECTURE.md)和[现行接口](doc/API.md)为准。
