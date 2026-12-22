# MelonHub 接口说明 · V44

## 1. 认证与调用顺序

| 使用场景 | 接口 | 凭据 |
|---|---|---|
| 课程等业务系统 | `/auth/login` 后访问 `/auth/*` | 用户的 `Authorization: Bearer <accessToken>`。多受众查询另带 `X-MelonHub-Application` 指定应用编码 |
| 控制台 | `/api/auth/console/login` 后访问 `/api/auth/console/me` 和 `/api/admin/*` | 具有控制台受众和管理权限的用户令牌 |
| 应用后端 | `/api/v1/*` | 服务端持有的 `X-API-Key`，只用于目录和全局角色申请 |
| 运维 | `GET /api/health` | 无需登录。监控端口只面向受信网络 |

本地 MVC 默认 8080，浏览器开发代理为 5174。FullPower 将 `POST /auth/login`、`GET /auth/me`、`GET /auth/permissions/{permission}`、`GET /auth/api-permissions` 和 `GET /auth/api-permissions/{operationId}` 转到 8082。退出、审计、目录和管理写入使用 MVC。两栈共用会话和受众规则。

首次登录提交如下结构，示例中的占位符在本地替换。不要把口令、令牌或密钥写在 URL 和日志中。

```json
{"username":"<登录名>","password":"<用户输入>","systems":["course-project-management"]}
```

登录成功返回 `accessToken`、`tokenType`、`expiresIn`。先读取 `/auth/me` 的身份信息，界面根据菜单和按钮权限渲染，业务后端独立核对 API 权限和资源归属。`POST /auth/logout` 成功返回 204，原令牌再次读取身份返回 401。应用密钥不授予用户权限。用户角色与部门选择无关，接入时使用 [SDK 2](../sdk/java/README.md)。

### 统一控制台登录与管理范围

R16 经 `POST /api/auth/console/login` 登录，使用 `GET /api/auth/console/me` 查询本人，`POST /api/auth/console/logout` 结束当前会话。开启统一模式后旧管理员入口退役。`/auth/login` 仍服务于课程等业务应用。

V44 将连续失败状态保存在统一凭据上，按账号跨实例生效。默认密码或动态口令连续失败 5 次时返回 403 和 `ACCOUNT_LOCKED`，锁定 15 分钟，沿用 `melonhub.admin-security.max-failures` 和 `melonhub.admin-security.lock-minutes`。锁定期间的请求不延长计时。需要二次验证而尚未提交动态口令时只返回 `MFA_REQUIRED`。登录成功或密码重设清零。锁定只阻止新的控制台登录，不阻断业务系统登录。已有会话仍须逐次校验状态及功能权限。请求频率另行限流。

V43 允许部门管理范围使用 `targetId` 或 1 至 200 个 `departmentIds`，不能同时传入。提交新范围替换全部管理部门，当前会话下次读取即生效。被管理范围引用的部门不能删除。该列表不向部门成员自动授予角色。

### 1.1 课程身份、组织和审计接口

课程接口的请求与响应见 [统一身份 OpenAPI](identity-openapi.yaml)。组织列表及部门成员使用目标应用的 `ORG_VIEW`。选择部门只筛选目录数据，用户的全局角色权限按应用独立计算。

`GET /auth/audit-logs` 要求课程受众的用户会话、有效的 `AV` API 映射及指定的部门范围。`GET` 与 `PUT /api/admin/authorization/users/{user}/applications/{app}/audit-scope` 读取及整体替换 `{"departmentIds":[1,2]}`。操作者需要角色管理功能、全部部门范围和目标应用范围。空列表清除授权范围，之后审计查询返回 403。用户的组织成员关系和岗位授予各自独立。

`POST /auth/audit-logs` 由课程后端在业务事务成功后调用，携带用户 `Authorization` 和课程应用 `X-API-Key`。明确传入的 `departmentId` 必须是写入者的成员部门。只有一个成员部门时可省略并自动归属。相同调用方、用户、`requestId` 和内容重试返回原记录。相同编号修改内容或明确的部门会返回 409。

### 1.2 平台菜单、按钮与 API 目录

| 接口 | 适用范围 |
|---|---|
| `GET /api/admin/authorization/applications` | `authorization.view` 加全部部门范围。按软件范围只返回 `id`、`code`、`name`、`enabled`，不要求 `org.view`。 |
| `GET /api/admin/authorization/applications/{app}/permissions` | 控制台以登录、分组、查看菜单、操作页面及按钮组织权限。`account.manage` 仅为保留历史签名而存在，已停用。 |
| `GET /api/admin/authorization/applications/{app}/api-catalog` | 选择控制台时按当前处理方法生成。`permissionIds` 标识实际菜单或按钮，`allRequired=true` 表示全部满足，`false` 表示任意一个。控制台条目的编号只用于展示。 |

例如 `POST /api/admin/authorization/role-grants/import` 同时要求 `authorization.assign` 和 `authorization.import`。审批和复核共享的决定入口接受任一对应功能，之后按业务类型检查。应用与部门范围、委派能力、目标对象仍单独校验。

控制台目录、内置权限、恢复角色不能通过常规增删改或导入来替换。停用、删除控制台、修改控制台编码及撤掉最后一个长期平台恢复管理员的有效资格会被拒绝。`api-decision` 不支持将控制台范围简化为单个操作编码，返回 400。请核对用户授权详情、控制台当前身份和具体目标。

### 1.3 业务应用 API 目录

对于课程等业务应用，平台管理员可在 `/api/admin/authorization/applications/{applicationId}/api-catalog` 单条维护受保护操作，或使用 `{"version":1,"operations":[...]}` 进行预览和增量导入。每项包含稳定 `code`、名称、HTTP 方法、路由模板、启用状态和可选 `authorityCode`。导入缺少的项目不会删除现有目录，重复导入返回 `UNCHANGED`，已有权限映射保留。

`authorityCode` 用于业务后端按权限码查询。课程应用的目录由 [课程 API 目录清单](../deploy/course-project-mgt-api-catalog.json) 提供参考。保存已有课程操作时必须保留该字段，否则按稳定标识判断会改变业务后端的授权语义。

## 2. 通用约定

- 请求体和响应体均为 JSON，请求须带 `Content-Type: application/json`，否则返回 415。
- 时间字段为带时区信息的 ISO-8601 字符串（`Z` 或 `+08:00` 结尾），请按带时区的时间解析。
- 路径必须是规范形式：每段只能由字母、数字和 `_ . @ -` 组成，不能以点开头，不能包含 `;`、`%` 转义、`..`、连续斜杠或结尾斜杠。不规范的路径一律返回 `400 INVALID_PATH`，不会进入任何业务处理。
- 每个响应都带 `X-Request-Id`。调用方可自带 8–64 位 `[A-Za-z0-9._-]` 的请求编号，服务会原样回传并写入日志；否则由服务生成。排查问题时请提供该编号。
- 响应统一带 `Cache-Control: no-store`、`X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY`、`Referrer-Policy: no-referrer` 和严格的 `Content-Security-Policy`。
- 一般控制台分页接口的参数为 `page`（从 1 开始，默认 1）和 `size`（默认 20，最大 200），响应形如 `{"items":[...],"total":123,"page":1,"size":20}`。
- 整组授权传 `roleIds` 表示最终集合。导入和单项授权有单独语义。

## 3. 全局授权管理

以下相对路径位于 `/api/admin/authorization`。管理员需要相应的 `authorization.view`、`authorization.configure`、`authorization.assign` 或 `authorization.import`。全局角色和约束需要全部部门和全部应用范围。应用配置另检查目标应用范围，控制台自身权限有附加保护。

| 操作 | 数据格式及规则 |
|---|---|
| `POST /applications/{app}/permissions`、`PUT /applications/{app}/permissions/{id}` | `code`、`name`、`enabled`、`kind`、可选 `parentId`、`route` 和非负 `sortOrder`。类型为 LOGIN、MENU、PAGE、BUTTON，节点和上级在同一应用内 |
| `POST /roles`、`PUT /roles/{id}` | 一次提交 `code`、`name`、`enabled`、`description`、`parentIds` 和 `permissionIds`。两个集合各至多 1000 项。角色不带部门或所属应用。同一角色可以引用多个应用的权限 ID |
| `GET /users/{user}/roles` | 读取用户的授予及有效期。批量修改前先取完整集合 |
| `PUT /users/{user}/roles` | `{"roleIds":[11,12]}` 整体替换，最多 500 项，空数组请求全部撤销。保留项沿用原有有效期。最终集合须符合约束 |
| `PUT /users/{user}/roles/{role}`、`DELETE /users/{user}/roles/{role}` | 设置单个授予或撤销。PUT 接受 `{"expiresAt":"2030-03-01T00:00:00Z"}`，不设期限可传 `{}` |
| `POST /role-grants/import` | 同时要求分配与导入功能。`{"grants":[{"externalId":"demo","roleCode":"teacher"}]}`，每批 1–500 行，行内可带 `expiresAt` |
| `GET /users/{user}/applications/{app}/permissions` | 查看指定用户在目标应用中的有效权限 |
| `GET /users/{user}/applications/{app}/api-decision?operation=…` | 按目录操作编码追踪指定用户的授权结果 |
| `PUT /applications/{app}/api-catalog/{id}/permissions` | `{"permissionIds":[101]}` 整体替换 API 关联 |
| `PUT /console-operators/{user}/scope` | `kind` 为 PLATFORM、DEPARTMENT 或 APPLICATION，按范围传 `targetId` 或 `departmentIds` |

创建角色示例中 101、202 代表两个应用中已经存在的权限。更新时保留希望保留的父角色与直接权限，避免将完整替换当作追加。

```json
{"code":"sharedReviewer","name":"联合复核员","enabled":true,"description":"复核两个系统的记录","parentIds":[],"permissionIds":[101,202]}
```

### 全局角色审批与复核

| 方法 | 路径 | 输入与结果 |
| --- | --- | --- |
| POST | `/api/v1/global-access-requests` | 申请应用密钥、`externalId`、`roleId`、`reason` 和可选 `durationDays`。该角色须涉及密钥所属应用，返回待审批编号。 |
| GET | `/api/admin/authorization/governance` | 可按 `status`、`page` 和 `size` 查询当前管理员范围内的申请与复核。 |
| POST | `/api/admin/authorization/governance/reviews` | 用 `userId`、`roleId` 和 `reason` 发起单笔分配复核，返回授权实例和涉及的应用。 |
| POST | `/api/admin/authorization/governance/{id}/decision` | 传 `decision`、`applicationIds` 及可选 `comment`。申请可批准或驳回，复核可保留或回收。 |

处理人须拥有相应管理功能、全部部门范围，以及角色涉及的每个应用的管理范围。批准和回收需要确认完整应用集合。集合变化返回 409，申请可驳回后按新范围重提，复核可保留后重新发起。回收只处理复核开始时的 `grantId`。期间分配被撤销、到期或重新授予时，结果为 `SKIPPED`。

申请时 `durationDays` 可省略或为 1–3650。批准、驳回、保留、撤销依次使用 `APPROVE`、`REJECT`、`KEEP`、`REVOKE`。业务端负责核准申请者的 `externalId`。

## RBAC2 和单用户联系方式

管理端统一使用 Authorization 头。约束资源在 /api/admin/authorization/constraints 下，GET 列表、POST 创建、PUT /{id} 更新、PUT /{id}/enabled 切换和 DELETE /{id} 删除。GET /status 传 userId、roleId 或 applicationId，应用视图按已有关系组汇总违规数量。修改角色时可用 PUT /api/admin/authorization/users/{id}/roles 提交完整 roleIds 数组，在同一事务内判断有向共现。

用户侧从有效授予展开父角色，角色侧汇总本角色和祖先显式配置的权限。按 ID 去重，自动推导的导航上级不参与静态约束计数。修改祖先会检查受影响的子角色及用户。若直接授权与继承授权互斥，返回 `409 CONSTRAINT_MUTUAL_EXCLUSION`，`violations` 给出规则编号，原关系保持不变。

| 参数 | 语义 |
|---|---|
| scope | USER_ROLE 或 ROLE_PERMISSION |
| type | CARDINALITY、MUTUAL_EXCLUSION、CO_OCCURRENCE 或已注册的插件类型 |
| params.kind | 省略或 GLOBAL。禁止以部门作为规则条件 |
| params.applicationId | 可选，限定目标应用 |
| params.minimum、maximum | 含边界的最小和最大数量，至少指定一个 |
| params.leftRoleId、rightRoleId | 相互排斥的两个角色 ID |
| params.requiredRoleId、companionRoleId | 持有前者时必须同时持有后者。约束权限时将两个参数名中的 Role 换成 Permission |
| enabled | 启用标记 |

GET /api/admin/users/{id}/contact 需要 user.manage 且授权覆盖用户全部部门，响应为 name、telephone，禁止 HTTP 缓存。姓名使用精确索引查找，个人联系方式不随列表或缓存批量返回。签名异常返回 409 INTEGRITY_VIOLATION。

例如，角色 11 与角色 12 必须按指定方向共现。仅持有 12 合法，只持有 11 会被拒绝。保存规则后用 `/constraints/status?userId=…` 检查现状。规则不自动添加配套角色。

```json
{"scope":"USER_ROLE","type":"CO_OCCURRENCE","params":{"requiredRoleId":11,"companionRoleId":12},"enabled":true}
```

## 用户、组织与会话

人员导入、身份凭据导入、角色授予是三个操作。`POST /api/admin/users/import` 按外部标识和 `departmentCodes` 建立或补齐成员关系，逐行报告结果。`POST /api/admin/identity/users/import` 接受含 `username`、`password`、`name`、`departmentIds` 的身份记录，涉及真实账号时应先核对更新影响。`DELETE /api/admin/users/{id}/sessions` 返回 `revoked` 计数。调岗不会修改全局角色。禁用账号、修改外部标识或强制下线会终止旧会话。

## Webhook

应用管理入口提供订阅、试投递和历史。按 `MelonHub-Delivery` 去重，按 `MelonHub-Event` 区分事件。授权变更对受影响应用发送 `user.roles.changed`，强制下线使用 `user.sessions.revoked`。接收端需更新事件名。不得依赖通知作为最终放行依据。

`MelonHub-Signature` 格式为 `t=<Unix 秒>,v1=<十六进制 HMAC-SHA256>`。对时间戳文本、点号和原始请求体拼接后验签，避免重新序列化 JSON。Java SDK 校验时间窗。成功返回 2xx，其他响应和超时会触发有限重试。

## 4. 限流与健康检查

每个软件的业务 API 调用按软件计数，默认每秒 1000 次（`.env` 的 `APP_RATE_LIMIT`，0 表示不限制）；管理员可以为单个软件设置独立上限，修改后各实例最多约 30 秒内生效。超过后返回 `429 RATE_LIMITED` 并带 `Retry-After: 1`。

默认启用跨实例全局限流（`GLOBAL_RATE_LIMIT=true`）：计数保存在 Redis 中，按 1 秒固定窗口统计，多个后端实例共享同一个额度。Redis 不可用、关闭缓存（`CACHE_ENABLED=false`）或设置 `GLOBAL_RATE_LIMIT=false` 时，自动退回各实例内存中的令牌桶，此时额度按实例分别计算。Redis 调用失败后，该实例在 5 秒内不再尝试 Redis，直接使用本地令牌桶。

管理员登录按来源地址限制为每分钟 10 次，同样经 Redis 在实例间共享。

`GET /api/health` 无需认证：

```json
{"status":"UP","database":"UP","storage":"mysql","cache":"UP","model":"RBAC2"}
```

数据库可用时返回 200，数据库不可用时返回 503 且 `status` 为 `DOWN`。`storage` 固定为 `mysql`。`cache` 为 `UP`、`RECOVERING`（Redis 刚恢复、正在完成缓存纪元推进）、`DOWN`（已回退到 MySQL 实时校验）或 `DISABLED`。缓存降级不影响授权正确性，也不会让健康检查失败。Redis 连接参数由 `REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD` 和 `REDIS_DATABASE` 提供。

## 5. 路由索引

下表以控制器声明为准。每项给出相对于该组根路径的路由，`（根）` 表示直接使用根路径。管理请求还需要对应功能点及资源范围。单独的管理员账号接口供已有管理流程使用，新控制台登录走统一身份。

### [IdentityController](../backend/src/main/java/com/melonhub/rbac/controller/IdentityController.java) · `/auth`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| POST | `/login` | `Requests.IdentityLogin` |
| POST | `/audit-logs` | `Requests.IdentityAuditWrite` |
| POST | `/logout` | — |
| GET | `/me` | — |
| GET | `/audit-logs` | — |
| GET | `/departments` | — |
| GET | `/departments/{departmentId}/users` | — |
| GET | `/permissions/{permission}` | — |
| GET | `/api-permissions/{operationId}` | — |
| GET | `/api-permissions` | — |
| GET | `/users/{userId}` | — |

### [ConsoleIdentityController](../backend/src/main/java/com/melonhub/rbac/controller/ConsoleIdentityController.java) · `/api/auth/console`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| POST | `/login` | `Login` |
| GET | `/me` | — |
| GET | `/permissions` | — |
| POST | `/logout` | — |
| PUT | `/password` | `Requests.PasswordChange` |
| POST | `/mfa/setup` | — |
| POST | `/mfa/confirm` | `Requests.MfaCode` |
| POST | `/mfa/disable` | `Requests.MfaDisable` |

### [BusinessController](../backend/src/main/java/com/melonhub/rbac/controller/BusinessController.java) · `/api/v1`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| GET | `/departments` | — |
| GET | `/departments/{dept}/users` | — |
| POST | `/global-access-requests` | `GlobalRequestInput` |

### [AuthorizationController](../backend/src/main/java/com/melonhub/rbac/controller/AuthorizationController.java) · `/api/admin/authorization`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| GET | `/applications/{app}/permissions` | — |
| POST | `/applications/{app}/permissions` | `PermissionInput` |
| PUT | `/applications/{app}/permissions/{id}` | `PermissionInput` |
| DELETE | `/applications/{app}/permissions/{id}` | — |
| GET | `/roles` | — |
| POST | `/roles` | `RoleInput` |
| PUT | `/roles/{id}` | `RoleInput` |
| DELETE | `/roles/{id}` | — |
| GET | `/users/{user}/roles` | — |
| PUT | `/users/{user}/roles/{role}` | `GrantInput` |
| DELETE | `/users/{user}/roles/{role}` | — |
| POST | `/role-grants/import` | `GrantImportInput` |
| GET | `/governance` | — |
| POST | `/governance/reviews` | `GlobalReviewInput` |
| POST | `/governance/{id}/decision` | `GlobalDecisionInput` |
| GET | `/console-operators/{user}/scope` | — |
| PUT | `/console-operators/{user}/scope` | `ConsoleScopeInput` |
| GET | `/users/{user}/applications/{app}/audit-scope` | — |
| PUT | `/users/{user}/applications/{app}/audit-scope` | `AuditScopeInput` |
| GET | `/users/{user}/applications/{app}/permissions` | — |
| GET | `/applications/{app}/api-catalog` | — |
| POST | `/applications/{app}/api-catalog` | `OperationInput` |
| PUT | `/applications/{app}/api-catalog/{id}` | `OperationInput` |
| PUT | `/applications/{app}/api-catalog/{id}/permissions` | `PermissionMapping` |
| DELETE | `/applications/{app}/api-catalog/{id}` | — |
| POST | `/applications/{app}/api-catalog/preview` | `ImportInput` |
| POST | `/applications/{app}/api-catalog/import` | `ImportInput` |
| GET | `/users/{user}/applications/{app}/api-decision` | — |
| GET | `/constraints` | — |
| POST | `/constraints` | `RuleInput` |
| PUT | `/constraints/{id}` | `RuleInput` |
| PUT | `/constraints/{id}/enabled` | `SwitchInput` |
| DELETE | `/constraints/{id}` | — |
| GET | `/constraints/status` | — |
| PUT | `/users/{user}/roles` | `GrantSet` |

### [AdminController](../backend/src/main/java/com/melonhub/rbac/controller/AdminController.java) · `/api/admin`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| GET | `/departments` | — |
| POST | `/departments` | `Requests.Department` |
| PUT | `/departments/{id}` | `Requests.Department` |
| DELETE | `/departments/{id}` | — |
| GET | `/applications` | — |
| POST | `/applications` | `Requests.Application` |
| PUT | `/applications/{id}` | `Requests.Application` |
| PATCH | `/applications/{id}/status` | `Requests.Enabled` |
| DELETE | `/applications/{id}` | — |
| GET | `/applications/{id}/keys` | — |
| POST | `/applications/{id}/keys` | `Requests.ApiKey` |
| DELETE | `/applications/{id}/keys/{keyId}` | — |
| POST | `/applications/{id}/rotate-key` | — |
| GET | `/users` | — |
| GET | `/users/export` | — |
| POST | `/users` | `Requests.UserCreate` |
| PUT | `/users/{id}/identity-password` | `Requests.IdentityPassword` |
| PUT | `/users/{id}` | `Requests.User` |
| PATCH | `/users/{id}/status` | `Requests.Enabled` |
| DELETE | `/users/{id}` | — |
| DELETE | `/users/{id}/sessions` | — |
| GET | `/audit/export` | — |
| GET | `/audit` | — |
| GET | `/audit/runtime` | — |
| GET | `/users/{id}/contact` | — |

### [GovernanceController](../backend/src/main/java/com/melonhub/rbac/controller/GovernanceController.java) · `/api/admin`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| POST | `/departments/import` | `Requests.DepartmentImport` |
| GET | `/applications/{id}/webhooks` | — |
| POST | `/applications/{id}/webhooks` | `Requests.Webhook` |
| PUT | `/webhooks/{id}` | `Requests.Webhook` |
| DELETE | `/webhooks/{id}` | — |
| GET | `/webhooks/{id}/deliveries` | — |
| POST | `/webhooks/{id}/test` | — |
| POST | `/users/import` | `Requests.UserImport` |
| PUT | `/applications/{id}/rate-limit` | `Requests.RateLimitUpdate` |
| GET | `/search` | — |
| GET | `/system/status` | — |
| GET | `/audit/verify` | — |

### [IdentityAdminController](../backend/src/main/java/com/melonhub/rbac/controller/IdentityAdminController.java) · `/api/admin/identity`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| POST | `/users/import` | `Requests.IdentityUserImport` |

### [AuthController](../backend/src/main/java/com/melonhub/rbac/controller/AuthController.java) · `/`

下表的 `/api/auth/*` 为旧独立管理员兼容接口。开启统一控制台后，旧管理员登录返回 410。R16 和前端均使用上文的 `/api/auth/console/*`。健康检查保持可用。

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| GET | `/api/health` | — |
| POST | `/api/auth/login` | `Requests.Login` |
| GET | `/api/auth/me` | — |
| POST | `/api/auth/mfa/setup` | — |
| POST | `/api/auth/mfa/confirm` | `Requests.MfaCode` |
| POST | `/api/auth/mfa/disable` | `Requests.MfaDisable` |
| POST | `/api/auth/logout` | — |
| PUT | `/api/auth/password` | `Requests.PasswordChange` |

### [AccountController](../backend/src/main/java/com/melonhub/rbac/controller/AccountController.java) · `/api/admin/accounts`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| GET | `（根）` | — |
| POST | `（根）` | `Requests.Account` |
| PUT | `/{id}` | `Requests.AccountUpdate` |
| PUT | `/{id}/password` | `Requests.PasswordReset` |
| POST | `/{id}/mfa/reset` | — |
| POST | `/{id}/unlock` | — |
| DELETE | `/{id}` | — |

### [AdminRoleController](../backend/src/main/java/com/melonhub/rbac/controller/AdminRoleController.java) · `/api/admin`

| 方法 | 路径 | 请求体类型 |
|---|---|---|
| GET | `/admin-functions` | — |
| GET | `/admin-roles` | — |
| POST | `/admin-roles` | `Requests.AdminRoleCreate` |
| PUT | `/admin-roles/{code}` | `Requests.AdminRoleUpdate` |
| DELETE | `/admin-roles/{code}` | — |

请求字段及长度请同时参考 [Requests](../backend/src/main/java/com/melonhub/rbac/dto/Requests.java)、[授权数据结构](../backend/src/main/java/com/melonhub/rbac/dto/AuthorizationContracts.java)和 [API 目录数据结构](../backend/src/main/java/com/melonhub/rbac/dto/ApiCatalogContracts.java)。

## 6. 错误处理

| 状态 | 调用方处理 |
|---|---|
| 400 / 415 | 校验参数、媒体类型和多受众应用选择 |
| 401 | 重新认证，禁止复用失效会话 |
| 403 | 检查应用登录权限、功能点和数据范围。禁止扩大目标范围重试 |
| 404 | 核实资源 ID 及版本。已移除的部门授权和权限上下文接口无兼容转发 |
| 409 | 根据错误码和约束编号修正最终集合。`INTEGRITY_VIOLATION` 需停止使用相关结果并核验数据 |
| 429 / 503 | 按 `Retry-After` 退避。写操作先核对是否已完成，避免重复提交 |

## 7. 监控端点

监控端口 8081 只监听 `127.0.0.1`（`MANAGEMENT_PORT` 可调整），提供：

- `/actuator/health`：数据库、Redis、磁盘等组件的详细健康状态。
- `/actuator/metrics`、`/actuator/prometheus`：标准 HTTP、JVM、Hikari 连接池、Lettuce（Redis 客户端）指标。
- `melonhub.cache.lookups`：权限缓存查找次数，标签 `kind`（如 `global`、`apikey` 或对应的缓存区域）和 `result`（`hit`、`miss`、`none`、`bypass`）。`bypass` 持续增长说明 Redis 不可用，校验正在走数据库。
