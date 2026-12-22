# MelonHub 需求规格说明书 · V44

## 1. 范围

MelonHub 管理统一身份、跨应用的全局角色、角色继承、RBAC2 约束及应用权限树。部门维护组织关系，并限定有数据范围要求的查询或管理操作。用户身份在跨部门、跨应用时保持唯一。课程、教学班和作业等业务对象仍由课程系统管理。

### 1.1 端到端验收场景

管理员在「软件接入」添加一个外部系统，确认一次性密钥后进入该应用的权限树。用例临时创建登录、菜单、页面以及「提交」「审核」两个按钮。为查询角色授予列表页，让提交角色和审核角色分别继承查询角色，再各自选择一个按钮。在「全局角色」里还可以为同一角色配置 MelonHub 控制台的菜单及按钮。

| 用例 | 前置条件与操作 | 可观察结果 |
|---|---|---|
| 外部系统接入 | 管理员有全部应用管理范围，创建唯一编码的软件 | 刷新后应用仍在。首次显示默认密钥，确认后进入该软件的权限页。内置控制台不提供外部权限增删入口 |
| 新增权限与继承 | 先建登录根，再按上级关系新增菜单、页面和按钮 | 重新打开角色可区分直接、继承和自动推导项。多个父角色提供同一项时，按 ID 去重 |
| 角色与权限互斥 | 将两个按钮设为互斥，尝试在一个角色中同时勾选，或从父角色继承其中一项再勾选另一项 | 均返回 409 和约束编号。违规角色、权限关系和签名均不落库 |
| 用户与角色互斥 | 将提交角色和审核角色设为互斥。先分配提交角色，再分配审核角色 | 第二次被拒绝，刷新后原分配仍在。经中间角色间接持有时也要校验 |
| 修改继承关系 | 编辑祖先的授权或父角色，导致既有子角色或用户违反规则 | 整笔修改拒绝。对同一变更按规则编号去重报告冲突。查询角色、用户或应用状态时口径一致 |

R35 的静态约束使用配置关系。用户侧从有效授予出发，角色侧从直接配置出发，沿角色继承关系取并集。停用仍保留配置关系。导航所需的自动上级节点不计入基数，也不能充当显式共现项。访问时另行检查用户、角色、应用和权限路径的启用状态及管理范围。

### 1.2 七大设计原则的验收要求

| 原则 | 对 MelonHub 的要求 | 如何验收 |
|---|---|---|
| 单一职责原则 | 校验器只解释一种约束，关系加载与 HTTP 返回各有边界 | 单测只传规则和关系快照即可判断互斥，不需要数据库或控制器 |
| 开闭原则 | 扩展一种规则时可新增并注册校验器，已有三类规则保持原行为 | 注册测试用时间窗规则，再验证未知规则不能静默通过 |
| 里氏替换原则 | 三套实现遵守同一同步用例契约，调用方切换策略时请求和结果语义不变 | 同一份成功和冲突用例分别运行，检查响应、持久化与回滚 |
| 依赖倒置原则 | Web 层通过用例端口工作，领域判断不依赖 ORM 或 HTTP | 搜索源码引用并检查单策略制品，另外两套实现缺席时仍可启动 |
| 接口隔离原则 | 身份读取、授权写入、约束和审计分别提供接口 | 同步实现独立构建，包内不出现响应式用例及 WebFlux、R2DBC 组件 |
| 迪米特法则（最少知识原则） | 页面提交标识和候选关系，控制器不遍历实体关系或操作底层表 | 通过多级继承、菱形继承和修改父角色测试，前端请求只提交直接关系 |
| 合成复用原则（组合聚合复用原则） | 使用端口与校验器组合完成校验，各实现不继承、调用其他策略的业务类 | 检查三种启动装配和每个包中的类引用，替换校验器无需继承另一策略 |

设计依据与代码入口见[架构设计第 8 节](ARCHITECTURE.md#principles)。浏览器写入测试只在独立的本机演练库进行，见[验证记录](验证记录.md)。

## 2. 参与者与边界

| 参与者 | 前置条件与权限 |
|---|---|
| 统一用户 | 账号和应用启用，具有目标应用登录权限。权限查询使用登录所得的受众令牌 |
| 全局授权管理员 | 通过控制台身份认证，具备对应功能及全量管理范围。授权、导入及约束管理分别检查功能 |
| 应用管理员 | 维护范围内的应用权限树和 API 目录。只管一个应用不能直接修改跨应用全局角色 |
| 组织管理员 | 按可见部门维护组织和成员关系。变更共享资料或撤销会话另需覆盖其全部部门 |
| 接入程序 | 用应用密钥访问业务目录或提交角色申请。用户权限判定使用统一身份 |
| 审计人员 | 按授权范围查询管理及业务日志。课程审计还需对应操作码和明确的数据范围 |

## 3. 功能需求、等价类与测试矩阵

R5、R8、R9、R10 沿用原编号，验收口径自 V41 更新。R1–R34 各行给出正常输入、持久化或可见效果、异常边界和测试入口。每项操作及其断言另见[逐项用例](需求追踪矩阵.md#逐项用例)。链接用于追踪代码，执行范围另见[验证记录](验证记录.md)。完整 HTTP 入口见[接口说明](API.md)。

| 需求 | 输入与操作 | 正常结果 | 异常与边界 | 测试入口 |
|---|---|---|---|---|
| R1 部门树 | 部门增删改、父子层级导入 | 组织树及成员查询同步变化 | 循环上级、存在成员或受限管理范围时禁止删除 | [directoryEditsAndRenamesHaveNoRoleOrApplicationDimension](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_DirectoryEditsAndRenamesHaveNoRoleOrApplicationDimensionIntegrationTest.java#L14)、[conflictingAndCyclicDepartmentsCannotBeImported](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_ConflictingAndCyclicDepartmentsCannotBeImportedIntegrationTest.java#L16) |
| R2 多部门用户 | 创建、改名、调岗、停用、强制下线 | 仅变更成员关系不影响角色或现有登录，改外部标识及停用会撤销会话 | 无权修改共享用户、未覆盖全部部门不得做全账号操作 | [departmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplications](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/DepartmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplicationsIntegrationTest.java#L21)、[renameAndDisableInvalidateExistingSessionsWithoutRemovingGrants](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/RenameAndDisableInvalidateExistingSessionsWithoutRemovingGrantsIntegrationTest.java#L18)、[scopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnership](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_ScopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnershipIntegrationTest.java#L13) |
| R2a 批量导入 | 按外部标识保存人员和部门 | 逐行报告新增、更新、失败，重放不重复授予 | 单行错误不得伪报成功 | [bulkImportCreatesUpdatesAndReportsRowErrors](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R02a_UserBulkImportIntegrationTest.java#L15)、[hierarchyReimportDoesNotCreateOrInheritGrants](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_HierarchyReimportDoesNotCreateOrInheritGrantsIntegrationTest.java#L13) |
| R3 应用管理 | 登记应用与独立限额 | 应用具有独立权限树、密钥和 API 目录 | 应用仍有权限时拒绝删除 | [applicationLifecycleKeepsItsOwnKeysAndIndependentLimits](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_ApplicationLifecycleKeepsItsOwnKeysAndIndependentLimitsIntegrationTest.java#L13)、[emptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannot](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/EmptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannotIntegrationTest.java#L19) |
| R4 应用凭据 | 创建、吊销、轮换有期限密钥 | 有效密钥只允许对应业务接口 | 到期、已轮换、已停用的密钥被拒绝 | [applicationsCanHoldSeveralKeysWithExpiryAndRevocation](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_ApplicationsCanHoldSeveralKeysWithExpiryAndRevocationIntegrationTest.java#L13)、[keyRotationRejectsOldKeyImmediately](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_KeyRotationRejectsOldKeyImmediatelyIntegrationTest.java#L13) |
| R5 全局角色边界 | 同一角色关联两个应用权限 | 用户只需一次授予，各应用按目标读取 | 部门变更不能自动加权或撤权，受限管理员禁止全局授权 | [oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/OneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestorsIntegrationTest.java#L17)、[scopedManagersAndApplicationKeysCannotWriteGlobalRoles](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/ScopedManagersAndApplicationKeysCannotWriteGlobalRolesIntegrationTest.java#L19)、[retiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembership](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/RetiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembershipIntegrationTest.java#L18) |
| R6 角色和应用权限 | 定义角色、父角色、应用权限树 | 选定节点及其可用祖先生效，不自动选取兄弟节点 | 非法父子关系被拒绝，停用祖先后子节点不可用 | [invalidTreeEditsAreRejectedAndDisablingAnAncestorSuppressesDescendants](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/InvalidTreeEditsAreRejectedAndDisablingAnAncestorSuppressesDescendantsIntegrationTest.java#L18) |
| R7 用户授予 | 整组替换或指定一项及有效期 | 对最终集合验约束，保留已有项的期限 | 单独增加依赖项的前件或删除所需项被拒绝 | [simultaneousCompanionsAndRemovalUseFinalSet](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/SimultaneousCompanionsAndRemovalUseFinalSetIntegrationTest.java#L18)、[changedExpiryCannotHideInvalidSignature](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/ChangedExpiryCannotHideInvalidSignatureIntegrationTest.java#L16) |
| R8 授权和目录导入 | 全局用户角色导入，按应用预览并增量导入 API | 角色分配与 API 权限映射分别维护 | 越权、无效关联或违反约束不得绕过校验 | [catalogImportsAreIncrementalAndDecisionTracksCurrentMapping](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/CatalogImportsAreIncrementalAndDecisionTracksCurrentMappingIntegrationTest.java#L21)、[exclusionRejectsEitherOrderAndSimultaneousGrant](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/R35_ExclusionRejectsEitherOrderIntegrationTest.java#L16)、[catalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperation](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/CatalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperationIntegrationTest.java#L19) |
| R9 登录 | 统一用户使用登录名、密码与目标应用登录 | 核对应用登录权限后建立带受众的会话 | 未授权应用、无效会话或错误受众拒绝 | [signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/SignedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponsesIntegrationTest.java#L27) |
| R10 有效权限 | 持令牌读身份、页面权限及 API 映射 | 返回目标应用的权限集合 | 多受众缺省目标或选择越界应用拒绝 | [signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/SignedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponsesIntegrationTest.java#L27) |
| R11 权限诊断 | 给定用户、应用和操作查询 | 判定随目录和全局角色变化 | 缺失映射不能视为允许 | [catalogImportsAreIncrementalAndDecisionTracksCurrentMapping](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/CatalogImportsAreIncrementalAndDecisionTracksCurrentMappingIntegrationTest.java#L21) |
| R12 全局申请 | 业务方申请，管理员确认所涉及的应用 | 批准后按角色在全部应用的权限生效 | 未确认影响范围时拒绝 | [globalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignments](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/GlobalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignmentsIntegrationTest.java#L21) |
| R13 授权复核 | 对一次授予发起复核 | 保留或按快照回收 | 同一角色重新授予后不得被旧复核误删 | [globalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignments](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/GlobalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignmentsIntegrationTest.java#L21) |
| R14 到期 | 指定用户角色有效期 | 有效时可用 | 到期后直接和继承权限均不贡献 | [expiredGrantDoesNotContributeInheritedRolePermissions](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/ExpiredGrantDoesNotContributeInheritedRolePermissionsIntegrationTest.java#L17) |
| R15 变更通知 | 订阅授权、会话事件 | 按受影响应用投递带签名通知 | 失败重排队，失效租约不得重复认领 | [webhookDeliveryIsSignedAndFailuresAreRescheduled](../backend/src/test/java/com/melonhub/rbac/requirements/d_governance/R15_WebhookDeliveryIsSignedAndFailuresAreRescheduledIntegrationTest.java#L21)、[revokingUserSessionsPublishesTheNewEventToMatchingSubscriptions](../backend/src/test/java/com/melonhub/rbac/requirements/d_governance/R15_RevokingUserSessionsPublishesTheNewEventToMatchingSubscriptionsIntegrationTest.java#L8)、[globalGrantChangesQueueUserEventsOnlyForAffectedApplications](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/GlobalGrantChangesQueueUserEventsOnlyForAffectedApplicationsIntegrationTest.java#L21) |
| R16 统一身份控制台登录 | 统一用户通过 `POST /api/auth/console/login` 登录，按请求复验权限 | 成功后清零连续失败次数，退出撤销本次会话。锁定到期自动恢复 | 默认前四次错误为 401，第五次锁定 15 分钟，触发锁定及锁定期内返回 403。动态口令错误与密码共用计数，仅缺少动态口令不计。其他用户和课程登录独立 | [currentConsoleOnlySignsInReadsProfileAndEndsTheSameSession](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R16_CurrentConsoleSignInProfileAndLogoutHttpTest.java#L12)、[currentConsoleRechecksLoginPermissionAndManagementScopeOnEachRequest](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R16_ConsoleAccessRevocationHttpTest.java#L11)、[unifiedLoginValidatesAnonymousPayloadBeforeAuthenticating](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R16_AnonymousConsolePayloadHttpTest.java#L26)、[unifiedLoginRejectsUnknownWrongAndDisabledCredentials](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R16_UnifiedLoginRejectsInvalidCredentialsHttpTest.java#L9)、[consoleLockoutCommitsAtThresholdAndRecoversWithoutLockingCourseOrOtherUser](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R16_ConsoleLockoutThresholdAndRecoveryHttpTest.java#L14)、[absentTotpDoesNotCountButWrongTotpSharesThePasswordFailureThreshold](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R16_ConsoleMfaSharesLockoutThresholdHttpTest.java#L10) |
| R17 二次验证 | 统一身份绑定并提交当前 TOTP | 有效验证码仅能消费一次 | 重放、跨会话复用被拒绝 | [unifiedConsoleTotpRequiresAndConsumesEachCodeOnceAcrossSessions](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/UnifiedConsoleTotpRequiresAndConsumesEachCodeOnceAcrossSessionsIntegrationTest.java#L23)、[concurrentUnifiedConsoleLoginsCanConsumeTheSameTotpCodeOnlyOnce](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R17_ConcurrentUnifiedConsoleTotpConsumptionHttpTest.java#L19) |
| R18 管理功能 | 控制台功能点与处理器一致 | 功能点及范围均满足才允许 | 普通角色配置权不可用于委派平台管理权 | [everyConsoleEndpointDeclaresAFunction](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R18_EveryConsoleEndpointDeclaresAFunctionIntegrationTest.java#L15)、[aPlatformOperatorWithGeneralRoleFunctionsCannotDelegateConsoleAdministration](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/APlatformOperatorWithGeneralRoleFunctionsCannotDelegateConsoleAdministrationIntegrationTest.java#L20) |
| R19 管理范围 | 按管理员层级、可管应用与单个或多个管理部门委派，改变范围后下一次请求立即生效 | 应用管理员只维护指定应用 | 越级委派与操作范围外组织均拒绝 | [managersCreateAdministratorsOnlyWithinTheirOwnScope](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R19_ManagersCreateAdministratorsOnlyWithinTheirOwnScopeIntegrationTest.java#L18)、[unifiedApplicationAdministratorManagesOnlyItsAssignedApplication](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/UnifiedApplicationAdministratorManagesOnlyItsAssignedApplicationIntegrationTest.java#L26)、[multipleDepartmentScopesRoundTripRestrictVisibilityAndProtectEachDepartment](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R19_MultipleDepartmentScopesHttpTest.java#L15) |
| R20 旧管理员兼容与主键 | 使用稳定数字 ID 访问管理资源 | 列表及详情识别同一对象 | 对已删除账号的校验不得影响同名新账号 | [accountListAndNumericEndpointExposeStableId](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R20_AdminAccountIdIntegrationTest.java#L22)、[aLoginCheckedAgainstADeletedAccountCannotOpenASessionForItsNamesake](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R20_ALoginCheckedAgainstADeletedAccountCannotOpenASessionForItsNamesakeIntegrationTest.java#L17) |
| R21 审计 | 查询、导出、验证哈希链 | 按范围返回可见记录，保留封存顺序 | 篡改或移除尾部可检出 | [auditChainVerifiesAndDetectsTampering](../backend/src/test/java/com/melonhub/rbac/requirements/f_audit_guard/R21_AuditChainVerifiesAndDetectsTamperingIntegrationTest.java#L11)、[exportsIncludeAllFilteredUsersAndOnlyVisibleAuditRows](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R02_UserAndAuditExportIntegrationTest.java#L22)、[auditVerifyNormalizesBothMaximumLimitInputsBeforeCallingTheUseCase](../backend/src/test/java/com/melonhub/rbac/requirements/f_audit_guard/R21_AuditVerifyNormalizesMaximumLimitHttpTest.java#L20) |
| R22 请求防护 | 请求管理接口，检查跟踪号及日志 | 返回请求编号与安全响应头 | 路径变体和凭据混用不能绕过认证 | [nonCanonicalPathsCannotBypassAuthentication](../backend/src/test/java/com/melonhub/rbac/requirements/f_audit_guard/R22_NonCanonicalPathsCannotBypassAuthenticationIntegrationTest.java#L15)、[responsesCarryRequestIdAndSecurityHeaders](../backend/src/test/java/com/melonhub/rbac/requirements/f_audit_guard/R22_ResponsesCarryRequestIdAndSecurityHeadersIntegrationTest.java#L11)、[adminAndBusinessEndpointsRequireDistinctCredentials](../backend/src/test/java/com/melonhub/rbac/requirements/a_org_app/R01_R04_AdminAndBusinessEndpointsRequireDistinctCredentialsIntegrationTest.java#L10) |
| R23 身份凭据 | 校验令牌、改密与退出 | 合法令牌可验，改密撤销原有各受众会话 | 篡改或错误受众被拒绝 | [RIdentityTokenRejectsTamperingAndWrongAudience](../backend/src/test/java/com/melonhub/rbac/requirements/g_identity/R23_RIdentityTokenRejectsTamperingAndWrongAudienceUnitTest.java#L12)、[unifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredential](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/UnifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredentialIntegrationTest.java#L23) |
| R24 课程权限 | 读取身份、组织、页面及 API 权限 | 角色名、界面权限和接口授权码按契约分别返回 | 角色名不等同于接口许可 | [courseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNames](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/CourseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNamesIntegrationTest.java#L27)、[courseDirectoryUsesGlobalPermissions](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/CourseDirectoryUsesGlobalPermissionsIntegrationTest.java#L21) |
| R25 课程审计 | 写入应用日志并按部门查询 | 同一事件幂等，限已授权部门 | 缺少 AV 或无明确数据范围不可读 | [writesIdempotentCourseAuditWithinItsApplication](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/WritesIdempotentCourseAuditWithinItsApplicationIntegrationTest.java#L26)、[courseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScope](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/CourseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScopeIntegrationTest.java#L25) |
| R26 控制台 | 路由鉴权、授权预览、会话竞争 | 整组编辑与后端一致 | 过时的 401 不得影响新会话 | [R06_ancestor-preview](../frontend/tests/R06_ancestor-preview.test.mjs)、[R06_enabled-permission-path](../frontend/tests/R06_enabled-permission-path.test.mjs)、[R34_disabled-role](../frontend/tests/R34_disabled-role.test.mjs)、[R05_cross-application-role](../frontend/tests/R05_cross-application-role.test.mjs)、[R34_diamond-inheritance](../frontend/tests/R34_diamond-inheritance.test.mjs)、[R26_authorization-pages](../frontend/tests/R26_authorization-pages.test.mjs)、[frontend/tests/api.test.mjs](../frontend/tests/api.test.mjs) |
| R27 SDK 2 | 业务后端传入身份令牌与应用 | 读取当前身份、权限、API 映射 | 缺令牌或请求错误不得扩大权限 | [sdk/java/src/test/java](../sdk/java/src/test/java) |
| R28 热读 | 缓存授权结果 | 命中复用，跨实例撤权及过期及时更新 | 故障回源，禁用时不访问 Redis | [globalPermissionEntriesExpireAndInvalidateAcrossInstances](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R14_R28_GlobalPermissionEntriesExpireAndInvalidateAcrossInstancesIntegrationTest.java#L23)、[writesProceedAndLookupsFallBackToTheDatabaseWhileRedisIsDown](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R28_WritesProceedAndLookupsFallBackToTheDatabaseWhileRedisIsDownUnitTest.java#L17) |
| R29 限流与可用性 | 跨实例共享限额并读取健康状态 | 同一窗口合并计数，报告数据库与缓存状态 | 超额返回 429 | [globalRateLimiterSharesOneRedisWindow](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R29_GlobalRateLimiterSharesOneRedisWindowIntegrationTest.java#L14)、[healthReportsDatabaseAndCache](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R29_HealthReportsDatabaseAndCacheIntegrationTest.java#L12) |
| R30 数据库守卫 | 选择独立测试库并检查 TLS | 三套策略使用已校验的连接 | 误指业务库或未满足 TLS 拒绝 | [acceptsOnlyDedicatedCloudSchemaWithTls](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R30_AcceptsOnlyDedicatedCloudSchemaWithTlsUnitTest.java#L11)、[fullPowerUsesOnlyGuardedTestCredentials](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R30_FullPowerUsesOnlyGuardedTestCredentialsUnitTest.java#L14) |
| R31 接口契约 | 采集 HTTP 响应结构 | 与入库快照一致 | 删除接口、字段变形可被检出 | [responseShapesMatchTheRecordedContract](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R31_ApiContractIntegrationTest.java#L17)、[noDepartmentAuthorizationStorageOrRoutesRemain](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/NoDepartmentAuthorizationStorageOrRoutesRemainIntegrationTest.java#L13)、[detectsMissingOperationsAndNestedShapeChanges](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/R31_DetectsMissingOperationsAndNestedShapeChangesIntegrationTest.java#L11) |
| R32 部署与升级 | 旧库副本升级、还原和重跑 | 待退役表全空且其他检查通过时可以升至 V41 | 已有历史关系须先单独核对，升级停止 | [appliesMigrationsToASeededV17SchemaWithoutChangingLegacyDecisions](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/LegacyAuthorizationMigrationTest.java#L30) |
| R33 三套后端 | 启动指定策略 | 15 个同步端口各有一个实现 | 跨实现依赖或重复装配失败 | [structuredStrategyWiresAllUseCasesExclusively](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/StructuredStrategyWiresAllUseCasesExclusivelyUnitTest.java#L32)、[dddStrategyWiresAllUseCasesExclusively](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/DddStrategyWiresAllUseCasesExclusivelyUnitTest.java#L32)、[fullPowerStrategyWiresAllUseCasesExclusively](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/FullPowerStrategyWiresAllUseCasesExclusivelyUnitTest.java#L32) |
| R34 角色继承 | 全局父角色有向无环图 | 有效授予贡献继承权限 | 禁止成环，授予过期后不能经父角色继续获权 | [expiredGrantDoesNotContributeInheritedRolePermissions](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/ExpiredGrantDoesNotContributeInheritedRolePermissionsIntegrationTest.java#L17) |

## 3A. 原子需求索引

基础路径 `A` 代表 `/api/admin/authorization`。资源 ID 按数字传入。

| 编号 | 原子动作 | 入口 |
| --- | --- | --- |
| R01.1 | 新增部门 | `POST /api/admin/departments` |
| R01.2 | 修改部门 | `PUT /api/admin/departments/{id}` |
| R01.3 | 删除无依赖部门 | `DELETE /api/admin/departments/{id}` |
| R01.4 | 删除有依赖部门并拒绝 | `DELETE /api/admin/departments/{id}` |
| R02.1 | 新增用户及组织成员关系 | `POST /api/admin/users` |
| R02.2 | 修改外部标识并撤销会话 | `PUT /api/admin/users/{id}` |
| R02.3 | 批量导入用户 | `POST /api/admin/users/import` |
| R03.1 | 新增应用 | `POST /api/admin/applications` |
| R03.2 | 修改应用资料 | `PUT /api/admin/applications/{id}` |
| R03.3 | 停用应用并失效密钥 | `PATCH /api/admin/applications/{id}/status` |
| R03.4 | 删除有依赖应用并拒绝 | `DELETE /api/admin/applications/{id}` |
| R04.1 | 新增、吊销和轮换 API Key | `/api/admin/applications/{id}/keys` |
| R05.1 | 查询全局角色 | `GET A/roles` |
| R06.1 | 新建全局角色 | `POST A/roles` |
| R06.2 | 整体修改角色、启用状态、权限及父角色 | `PUT A/roles/{id}` |
| R06.3 | 删除无依赖角色 | `DELETE A/roles/{id}` |
| R06.4 | 新建应用权限节点 | `POST A/applications/{app}/permissions` |
| R06.5 | 修改或停用节点 | `PUT A/applications/{app}/permissions/{id}` |
| R06.6 | 删除节点 | `DELETE A/applications/{app}/permissions/{id}` |
| R07.1 | 替换用户的全局角色集合 | `PUT A/users/{user}/roles` |
| R07.2 | 设置单项和有效期 | `PUT A/users/{user}/roles/{role}` |
| R07.3 | 撤销单项 | `DELETE A/users/{user}/roles/{role}` |
| R08.1 | 导入全局授予 | `POST A/role-grants/import` |
| R08.2 | 预览或导入应用 API 目录 | `POST A/applications/{app}/api-catalog/preview`、`/import` |
| R09.1 | 登录、退出 | `POST /auth/login`、`POST /auth/logout` |
| R10.1 | 查询身份和有效权限 | `GET /auth/me`、`GET /auth/permissions/{permission}` |
| R10.2 | 查询应用 API 权限 | `GET /auth/api-permissions`、`GET /auth/api-permissions/{operationId}` |
| R11.1 | 指定应用和用户诊断 | `GET A/users/{user}/applications/{app}/api-decision?operation=…` |
| R12.1 | 业务端提交申请 | `POST /api/v1/global-access-requests` |
| R12.2 | 批准或驳回 | `POST A/governance/{id}/decision` |
| R13.1 | 发起复核 | `POST A/governance/reviews` |
| R13.2 | 保留或按授权快照回收 | `POST A/governance/{id}/decision` |
| R16.1 | 统一身份控制台登录 | `POST /api/auth/console/login` |
| R16.2 | 查询当前身份并退出 | `GET /api/auth/console/me`、`POST /api/auth/console/logout` |
| R16.3 | 按账号检查锁定、到期及成功清零 | `POST /api/auth/console/login` |
| R23.1 | 撤销用户会话 | `DELETE /api/admin/users/{id}/sessions` |
| R25.1 | 配置课程审计范围 | `PUT A/users/{user}/applications/{app}/audit-scope` |

## 4. 非功能要求

- 同一数据库和契约支持三套策略。每次变更在服务端鉴权、校验和签名。全局用户角色、角色权限及约束不以部门为键。
- 组织变更不隐含任何授予。导入账号、导入角色、导入应用目录和配置课程可查部门是四种独立操作。
- 用户口令、明文联系方式、令牌、密钥不进入请求日志。签名异常停止授权，日志或缓存故障按各自降级策略处理。
- 迁移前必须在备份副本验证，保留恢复点。旧库中有待退役数据时不得猜测其全局含义。详见[部署手册](../deploy/README.md)。

## 5. 自动化执行和边界

R1–R34 的方法链接见上表。R35–R40 另外区分正常空间、异常空间及边界值。HTTP 以真实测试库和受控会话为主，框架边界、故障注入和加密基元用单测，前端用 Node 组件及浏览器路由检查。测试要求、实际运行与人工演示分开记录。见[需求追踪矩阵](需求追踪矩阵.md)和[验收对照](需求与验收对照.md)。

## 5A. 统一身份与授权需求 R35–R40

### 验收条件

| 编号 | 参与者与前置条件 | 输入与成功结果 | 拒绝条件 | 数据变化 | 自动化入口 |
|---|---|---|---|---|---|
| R35 | 有权管理全局授权的操作员，用户、角色和应用已存在 | 提交关系的目标集合或增删操作。基数含上下界，互斥双向，共现有向 | 参数错误 400，激活规则被违反 409，返回全部受影响的约束编号 | 同一事务内更新授予、关联签名及审计，失败不留下部分关系 | oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors、coOccurrenceRequiresCompanionRole |
| R36 | 身份用户与有管理权限且覆盖该用户全部部门的操作员，已装载对应密钥版本 | BCrypt 核对口令，按用户 ID 读取解密后的姓名及电话，空电话显示未登记 | 未登录 401，越权 403，验签或密文认证失败 409 INTEGRITY_VIOLATION | 仅持久化口令哈希、姓名和电话密文、姓名检索值、签名及密钥版本 | R36_ContactHttpIntegrationTest、recordSignerBindsRecordFieldsAndVersion、oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors |
| R37 | 审计管理员，日志库可单独启停 | 在 /api/admin/audit/runtime 以请求编号、操作人和时间检索，跨上海自然月合并分页 | 非正 ID、非法编号、时间或分页越界 400。日志库不可用时返回 available=false | 月集合保存操作摘要，不写请求体和联系方式。日志库写入失败不回滚业务 | requestIdActorAndPaginationRespectBothBounds、queryAppliesFiltersAcrossMonthlyCollections、LayerLoggingAspectUnitTest |
| R38 | 已获得授权的调用方，可访问 Redis 和 MySQL | 重复查询同一用户和应用的权限，缓存命中不发 SQL，过期和变更后重读 | 权限已撤销时拒绝。缓存连接中断可回源 | 代标记隔离在途写入。恢复后先推进 epoch，再复用热读 | globalPermissionEntriesExpireAndInvalidateAcrossInstances、writesProceedAndLookupsFallBackToTheDatabaseWhileRedisIsDown、R39_ReactiveHttpIntegrationTest |
| R39 | 统一身份调用方，FullPower 启用独立 Netty 端口 | 目标应用、授权头、权限代码。登录与四类读请求的状态码和字段与 MVC 保持一致 | 空请求 400，无效或注销令牌 401，无目标应用登录权限 403，多受众未指定应用 400 | 登录创建 MySQL 会话。读快照按会话散列和目标应用区分，缓存加密，退出使旧快照失效 | R39_ReactiveHttpIntegrationTest、R31_ApiContractIntegrationTest、oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors |
| R40 | 部署人员，配置一个后端策略与可用数据源 | structured、ddd、fullpower 三种取值。每个同步用例一个实现，仅 fullpower 装配响应式端口 | 交叉引用、重复装配、领域层直接依赖框架均不得通过构建验收 | 切换策略共用同一套表、签名格式和 HTTP 契约 | structuredStrategyWiresAllUseCasesExclusively、backendImplementationsHaveNoCrossReferences |

### 等价类表

| 需求 | 正常空间 | 异常空间 | 验收方法 |
|---|---|---|---|
| R35 | 通过父角色取得配套权限，多路径只计一次 | 修改祖先导致后代冲突，继承角色与直接授予互斥 | editingAncestorChecksEveryExistingChildBeforeWriting、inheritedRolesCannotBypassMutualExclusionOrStatus、inheritedCompanionCountsOnceAcrossDiamondWithoutAutomaticMenuAncestors |
| R35 | 一次授予 A、B。满足共现后正常提交 | 单独授 A 或先撤 B。互斥时按两种顺序授予及整组授予 | simultaneousCompanionsAndRemovalUseFinalSet、exclusionRejectsEitherOrderAndSimultaneousGrant |
| R35 | 权限树中的指定权限和配套权限一起配置 | 互斥与共现同时违反。新规则生效后已有关系不合规 | rolePermissionConflictAndCompanionAreCheckedOnBothSides、applicationStatusDetectsExistingViolationAndExcludesOtherApplications |
| R35 | 按角色和应用查询生效规则，停用后消失 | 两个主体同时传入、主体及应用都缺失、非法类型或相同关系端点 | statusChecksSubjectApplicationAndEnabledBoundaries、malformedBoundsAndPairsAreRejectedBeforePersistence |
| R36 | V17 备份还原，旧记录升级、重跑及轮换 | 未知版本、信封损坏、删除已签名关联后再轮换 | appliesMigrationsToASeededV17SchemaWithoutChangingLegacyDecisions、rejectsInvalidVersionsAndMalformedEnvelopes、secondPageRotationPreservesValuesAndRefusesToResignTampering |
| R35 | 增加校验器并注册新类型 | 时间窗外拒绝，未知规则不得默许 | registeredCheckerNeedsNoTableOrEngineChange |
| R36 | 更换部门、退出最后一个部门后原授权继续有效 | 改登录名、停用账号会撤销会话，旧接口不可访问 | departmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplications、renameAndDisableInvalidateExistingSessionsWithoutRemovingGrants、noDepartmentAuthorizationStorageOrRoutesRemain |
| R36 | 合法登录和明文回显，相同明文产生不同密文 | 篡改用户字段、授予过期时间、移除角色权限关联 | contactRequiresLoginAndDetectsModifiedProfile、fieldCipherRoundTripsWithRandomIv、changedExpiryCannotHideInvalidSignature、removalOfSignedPermissionIsDetected |
| R37 | 按请求和操作人过滤，跨月检索 | 日志库写失败、查询不可用、请求编号含空格 | queryAppliesFiltersAcrossMonthlyCollections、logStoreFailureDoesNotFailBusinessCall、returnsUnavailableWhenLogQueryFails、requestIdActorAndPaginationRespectBothBounds |
| R38 | 恢复时先切换代号再读取，撤权后读到拒绝 | 在途旧读回填、缓存恢复时写入未结束 | staleReadTicketCannotRefillLiveGeneration、redisRecoveryAdvancesEpochBeforeHotReads |
| R38 | 冷读及热读决定一致 | Redis 故障、禁用、跨实例撤权，角色影响两个应用 | globalPermissionEntriesExpireAndInvalidateAcrossInstances、updatingGlobalRoleInvalidatesBothApplicationGenerations、writesProceedAndLookupsFallBackToTheDatabaseWhileRedisIsDown、disabledCacheNeverTouchesRedis |
| R39 | Vite 在 FullPower 中把五条身份路径转至 8082，含查询串 | 非 FullPower、退出、路径多一段或缺少权限代码均沿用 8080 | frontend/tests/identity-routing.test.mjs |
| R39 | 网络已断开时替换过期连接，业务语句只交给新连接一次 | 再次取得失效连接后拒绝执行，重试次数有上限 | borrowChecksTheRemoteBeforeDispatchingTheFirstRequestAfterIdle、invalidSecondConnectionFailsWithoutExecutingAnyBusinessQuery |
| R39 | 两栈使用同一会话查询，实际 TCP 请求核对 JSON 快照 | 空 JSON、错误受众、失效会话 | bothHttpStacksRespectSnapshotRevocationAndCachedRead、signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses |
| R40 | 三个配置逐一启动 | 多个策略同时出现或领域层引用持久化实现 | domainContractsAndCommandsDoNotLeakStorageOrWebTypes、fullPowerUseCasesDelegateToCatalogs、structuredStrategyWiresAllUseCasesExclusively、dddStrategyWiresAllUseCasesExclusively、fullPowerStrategyWiresAllUseCasesExclusively、backendImplementationsHaveNoCrossReferences、fullPowerDomainLayerIsPureJavaWithoutFrameworkDependencies |

### 边界值表

| 需求 | 边界内输入及结果 | 边界外输入及结果 | 方法或前端组件 |
|---|---|---|---|
| R35 | 最大值 0 时空集。最小值和最大值同为 1 时持有一项 | 最大值 0 时增加一项，范围为 1 时删除唯一项或增加第二项均拒绝 | perApplicationLimitAndInvalidBounds、cardinalityLowerAndUpperBoundsCoverBothRelationships |
| R35 | 0 和 2147483647 为有效基数 | -1、2147483648、非整数、最小值大于最大值均提示错误 | ConstraintSummary |
| R36 | 升级到 V41 前验证旧签名，第 250、251 条可跨页轮换。待退役表为空并符合其他检查时允许升级 | 有一条历史授权也必须在删除之前中止，禁止静默提升为全局授权 | domainMigrationRotatesCompositeKeysAndRejectsMissingOrChangedSignatures、appliesMigrationsToASeededV17SchemaWithoutChangingLegacyDecisions |
| R36 | 每页 250 条。第 250、251 条跨页签名、换钥后仍可读 | 旧版本 0 表示无旧钥。负数、旧版等于新版或当前 0 拒绝 | secondPageRotationPreservesValuesAndRefusesToResignTampering、rejectsInvalidVersionsAndMalformedEnvelopes |
| R36 | 未登记电话对应空字符串。已登记电话按文本显示 | 更改一处已签名字段返回 409。标签中的姓名按文本转义 | contactRequiresLoginAndDetectsModifiedProfile、UserContact |
| R37 | 请求编号 128 字符，操作人 1，单页 500，页码乘大小 10000，跨度 93 天 | 129 字符、操作人 0、单页 501、乘积 10500、时间相等或多一秒均拒绝 | requestIdActorAndPaginationRespectBothBounds、runtimeWindowAllowsExactlyNinetyThreeDays、RuntimeFilterStatus |
| R38 | 到期前命中有效授权 | 到期后失效，包括继承起点 | globalPermissionEntriesExpireAndInvalidateAcrossInstances、expiredGrantDoesNotContributeInheritedRolePermissions |
| R39 | 一个受众可以省略目标，请求退出前可用 | 两个受众省略目标返回 400，退出后的首个请求返回 401 | signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses、bothHttpStacksRespectSnapshotRevocationAndCachedRead |
| R40 | 15 个同步端口分别唯一，FullPower 另有 1 个响应式入口 | 其余两种策略必须有 0 个响应式入口。维护停用后不能保留维护服务 | structuredStrategyWiresAllUseCasesExclusively、maintenanceDisabledSuppressesBothMaintenanceServices |

部署策略重跑同一组 HTTP 测试。控制器鉴权、缓存失效和跨应用授权用真实固件，插件、加密、故障注入及包引用用单元测试补充。前端的 R35_cardinality-form.test.mjs、R35_constraint-pair.test.mjs、R36_user-contact.test.mjs、R37_runtime-log-filters.test.mjs 直接编译三个页面使用的 Vue 单文件组件，以服务端渲染断言可见结果。


## 测试文件与发布前验证

后端每个测试方法有独立的 `*Test.java` 文件。用于独立 MongoDB 演练的文件名为 `R37_LocalMongoRehearsalIT.java`。参数化输入及边界表放在测试文件或共用夹具的开头，共用数据准备放在 `*Fixture.java` 或 `*Support.java`。前端同样按测试命名组织在 `frontend/tests/`，共用装载及渲染代码放在 `*-fixture.mjs`。需求表中的方法链接可直接定位到拆分后的独立文件。

V42 控制台区分菜单查询与按钮写权限，批量授予同时要求分配和导入两项功能。应用管理员可以查其应用的审计，按应用管理范围不会获得组织维护权。恢复角色关联的存量记录保持原样，恢复入口要求至少保留一个有登录凭据、启用、永久获授该角色的全平台操作员。
