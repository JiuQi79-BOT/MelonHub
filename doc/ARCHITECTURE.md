# MelonHub 架构 · V42

## 1. 全局授权与组织关系

```text
RBAC2   用户 ──全局授予──▶ 全局角色 ──权限关联──▶ 各应用权限树 ──映射──▶ API
           基数 / 互斥 / 共现      ↑ 父角色继承      基数 / 互斥 / 共现

组织    用户 ──成员关系──▶ 部门树           数据范围 ──限制──▶ 可操作的记录
```

功能授权从用户和全局角色出发。应用决定读取哪棵权限树。部门只用于组织关系和数据范围，既不拥有角色，也不作为角色或权限的命名空间。

例如，教师在两个部门任职，课程系统的登录权来自一个全局角色。调往另一部门后仍可登录课程系统。若还需查询课程审计，必须另有有效的 `AV` 映射，并被明确授予相应部门的数据范围。仅加入部门不会得到任何角色。员工离职应停用账号并按流程撤销授权，不能只移出部门。

## 2. 写入、继承和约束

1. `AuthorizationController` 按功能点和管理范围鉴权。全局授予及约束要求全量范围，应用管理员只维护其有权管理的应用配置。控制台自身高权限的委派还需专门校验。
2. 同步用例按变更后的关系构造候选集合。角色继承在平台范围内形成有向无环图。权限父子关系保持在单一应用内。
3. `USER_ROLE` 和 `ROLE_PERMISSION` 都由 `ConstraintChecker` 插件处理。基数上下界可相等，互斥双向，共现有向。可按应用限定校验对象。若 A 依赖 B，整组授予 A、B 可行，先只授 A 或事后只撤 B 均不允许。
4. 校验通过才保存业务关系、签名和审计。生效中的规则若与已有数据冲突，可在约束状态中查看，不会自动补权。新增类型按现有 `supports`、参数接受和 `validate` 契约注册实现，可复用表和执行流程。三套策略均有独立实现和公共契约测试。
5. 全局变更需考虑所有受影响应用，申请批准时确认应用集合，复核只回收快照对应的 `grantId`。用户授权变化通过事务外盒通知接入方。

## 3. 读取、会话和数据范围

登录验证 BCrypt、用户可用性及目标应用登录权，创建数据库会话并签发带受众的身份令牌。每次读取验证有效会话及目标应用，解析尚未过期的授予和可用父角色，折算权限祖先及 API 映射。停用上级后其后代不能继续生效。角色名称、界面权限及接口操作码分别返回。

组织变更保留会话和全局授予。改登录标识、账号停用、凭据修改及强制下线会撤销相应会话。控制台功能与其可管理对象分别校验。课程内课程、教学班等对象归属继续由课程应用判断。

## 4. 存储、安全和性能

| 位置 | 数据、校验和失败语义 |
|---|---|
| MySQL | `users` 和身份凭据，全局角色、授予、权限映射与角色继承，部门及成员，约束、业务审计和投递队列。Flyway 管理升级 |
| 数据保护 | BCrypt 只保存口令摘要。姓名和电话以独立随机 IV 的 AES-GCM 加密，姓名另有检索值。验签覆盖用户、全局授予和角色权限，角色权限集合另有封签，删除关系也可检出。异常返回 409，禁止直接对可疑数据重签 |
| Redis | Spring Cache 与响应式热读分别按用户、会话、应用等必要维度缓存，失效代号阻止过时结果回填。有效期受授予到期限制。缓存不可用时回源，恢复时更新纪元。跨实例限额在 Redis 不可用时降级为实例内限流 |
| MongoDB | Spring Data MongoDB 按上海自然月写入运行日志，支持跨月、请求编号和操作人查询。写入失败不回滚业务，查询返回可用状态。MySQL 中的业务审计链单独验证 |
| 凭据 | 签名与加密使用独立密钥，按版本读取。Webhook 验签基于原始请求体。禁写令牌、口令、密钥和明文联系方式到日志 |

## 5. 数据库切换

`V41__GlobalRolesOnly` 先核查 13 张待退役表和存量约束。只要有未处理的旧授权数据或非全局规则，就在删除前中止。满足条件后移除旧表及用户的当前部门列，安全版本列改为 `security_version`，迁移控制台功能编码和会话撤销订阅。用户签名序列保留一个固定空位，以便验证历史签名。历史迁移仍可重放，线上没有旧模型运行开关。

## 6. 工程分层与三策略后端（Structured / DDD / FullPower）

同一 Spring 应用按 melonhub.backend-strategy 排他选择 structured、ddd 或 fullpower。默认 structured，正式部署为 fullpower。调用方使用 service.port 的 15 个同步用例。FullPower 另提供 ReactiveIdentityUseCase。各策略目录没有互相转发，入口 DTO、安全上下文、错误映射和底层技术设施仍在模块内共享。

| 阅读问题 | Structured | DDD | FullPower |
|---|---|---|---|
| 角色授权的事务入口 | StructuredAuthorizationService | DddAuthorizationService | FullPowerAuthorizationService |
| 权限树规则 | Service 装载并校验 | ApplicationPermission 校验应用层装载的树 | ApplicationPermission 通过领域仓储加载并校验同应用的节点 |
| 谁组织候选集合 | 事务脚本 | DddAuthorizationCatalog，经领域服务与对象校验 | AuthorizationCatalogService，经领域对象装载关联数据 |
| 谁决定约束是否满足 | StructuredConstraintService 和检查器 | Rbac2DomainService 分配给 UserAggregate 或 RoleAggregate | User、Role 借助 ConstraintDependencies 读取规则并校验 |
| 谁保存角色 | DAO | 应用服务通过领域仓储 | GlobalRole.save 使用注入的仓储 |
| 同步读与审计 | 策略内声明缓存，经端口访问基础设施 | 独立适配器 | 独立适配器及响应式缓存 |

**高频路径**　两组代理在 FullPower 时把 POST /auth/login、GET /auth/me、GET /auth/api-permissions、GET /auth/api-permissions/{operationId}、GET /auth/permissions/{permission} 分发至 Reactor Netty。ReactiveIdentityHandler 调用 FullPowerReactiveIdentityService，数据库适配器使用 Spring DatabaseClient 与独立的 R2DBC 池。BCrypt 工作离开事件循环。注销、管理与治理经 MVC，授权与会话失效要在两个入口同时可见。

**设计选择**　四种设计的九个维度、授权和共现用例、真实源码及测试入口见[四种设计比较](结构化设计与DDD设计的区别与联系.md)。函数式设计只比较纯计算、组合与外部副作用的边界。已有 record、Stream 和集合工厂可以直接用于三套实现。领域及包关系见[后端 UML 与代码导读](后端UML与代码导读.md)。



### 控制台 V42

V42 调整内置菜单和按钮的层级，保留权限 ID 与现有授予。控制台操作目录来自 MVC 路由及 `@RequiresFunction`，批量导入同时要求分配和导入权限。应用范围管理员的组织操作与按应用查看审计分别判断。平台恢复角色保持固定，最后一位拥有永久授予、平台范围和登录凭据的启用管理员受保护。

## 7. 证据与限制

[需求规格](requirements.md)按需求链接测试，[接口说明](API.md)列举路由，[验证记录](验证记录.md)区分自动化、备份副本和正式入口验证。生产单后端副本仍有重启窗口。版本回退必须按[部署手册](../deploy/README.md)联合恢复程序、数据库和相应密钥。
