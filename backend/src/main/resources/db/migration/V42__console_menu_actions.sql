-- 保留已有权限 ID 和签名关系。菜单查看权和操作按钮同级分组，写权限不会推导出额外的读权限。
-- 仅新增无业务权限码的分组和页面。课程应用及其映射不参与迁移。
SET @mh_console = (SELECT id FROM applications WHERE code='melonhub-console');
UPDATE application_permissions SET name='登录 MelonHub 控制台', sort_order=0
WHERE application_id=@mh_console AND code='console.login' AND kind='LOGIN';
SET @mh_login = (SELECT id FROM application_permissions WHERE application_id=@mh_console AND code='console.login' AND kind='LOGIN');
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_login,'console.menu.directory','组织与软件','MENU',NULL,10,TRUE);
SET @mh_group = LAST_INSERT_ID();
UPDATE application_permissions SET parent_id=@mh_group,name='查看部门、用户与软件',kind='MENU',route='/users',sort_order=10
WHERE application_id=@mh_console AND code='org.view';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_group,'console.departments','部门管理','PAGE','/departments',20,TRUE);
SET @mh_page = (SELECT id FROM application_permissions WHERE application_id=@mh_console AND code='console.departments');
UPDATE application_permissions SET parent_id=@mh_page,name='维护和导入部门',sort_order=10
WHERE application_id=@mh_console AND code='department.manage';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_group,'console.users','用户管理','PAGE','/users',30,TRUE);
SET @mh_page = (SELECT id FROM application_permissions WHERE application_id=@mh_console AND code='console.users');
UPDATE application_permissions SET parent_id=@mh_page,name='新建、编辑与导入用户',sort_order=10
WHERE application_id=@mh_console AND code='user.manage';
UPDATE application_permissions SET parent_id=@mh_page,name='启停用户与强制下线',sort_order=20
WHERE application_id=@mh_console AND code='user.status';
UPDATE application_permissions SET parent_id=@mh_page,name='删除用户',sort_order=30
WHERE application_id=@mh_console AND code='user.delete';
UPDATE application_permissions SET parent_id=@mh_page,name='管理用户登录凭据',sort_order=40
WHERE application_id=@mh_console AND code='user.credentials';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_group,'console.applications','软件接入','PAGE','/applications',40,TRUE);
SET @mh_page = (SELECT id FROM application_permissions WHERE application_id=@mh_console AND code='console.applications');
UPDATE application_permissions SET parent_id=@mh_page,name='管理应用与限流',sort_order=10
WHERE application_id=@mh_console AND code='application.manage';
UPDATE application_permissions SET parent_id=@mh_page,name='管理应用密钥与 Webhook',sort_order=20
WHERE application_id=@mh_console AND code='application.credentials';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_login,'console.menu.access','授权管理','MENU',NULL,20,TRUE);
SET @mh_group = LAST_INSERT_ID();
UPDATE application_permissions SET parent_id=@mh_group,name='查看全局授权与约束',kind='MENU',route='/authorization',sort_order=10
WHERE application_id=@mh_console AND code='authorization.view';
UPDATE application_permissions SET parent_id=@mh_group,name='全局授权操作',kind='PAGE',route='/authorization',sort_order=20
WHERE application_id=@mh_console AND code='console.authorization';
SET @mh_page = (SELECT id FROM application_permissions WHERE application_id=@mh_console AND code='console.authorization');
UPDATE application_permissions SET parent_id=@mh_page,name='配置角色、权限与约束',sort_order=10
WHERE application_id=@mh_console AND code='authorization.configure';
UPDATE application_permissions SET parent_id=@mh_page,name='分配与撤销角色',sort_order=20
WHERE application_id=@mh_console AND code='authorization.assign';
UPDATE application_permissions SET parent_id=@mh_page,name='批量导入角色分配',sort_order=30
WHERE application_id=@mh_console AND code='authorization.import';
UPDATE application_permissions SET parent_id=@mh_page,name='委派平台授权与管理范围',sort_order=40
WHERE application_id=@mh_console AND code='role.manage';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_login,'console.menu.governance','审批与复核','MENU',NULL,30,TRUE);
SET @mh_group = LAST_INSERT_ID();
UPDATE application_permissions SET parent_id=@mh_group,name='查看审批与复核',kind='MENU',route='/authorization?tab=governance',sort_order=10
WHERE application_id=@mh_console AND code='governance.view';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_group,'console.reviews','审批与复核操作','PAGE','/authorization?tab=governance',20,TRUE);
SET @mh_page = (SELECT id FROM application_permissions WHERE application_id=@mh_console AND code='console.reviews');
UPDATE application_permissions SET parent_id=@mh_page,name='审批授权申请',sort_order=10
WHERE application_id=@mh_console AND code='request.approve';
UPDATE application_permissions SET parent_id=@mh_page,name='发起与处理权限复核',sort_order=20
WHERE application_id=@mh_console AND code='review.manage';
INSERT INTO application_permissions (application_id,parent_id,code,name,kind,route,sort_order,enabled)
VALUES (@mh_console,@mh_login,'console.menu.security','安全与审计','MENU',NULL,40,TRUE);
SET @mh_group = LAST_INSERT_ID();
UPDATE application_permissions SET parent_id=@mh_group,name='查看审计与运行日志',kind='MENU',route='/audit',sort_order=10
WHERE application_id=@mh_console AND code='audit.view';
UPDATE application_permissions SET parent_id=@mh_group,name='查看系统状态',kind='MENU',route='/status',sort_order=20
WHERE application_id=@mh_console AND code='system.view';
-- 旧独立管理员入口已退役。保留已有签名关联，不再允许授予该能力。
UPDATE application_permissions SET parent_id=@mh_group,name='旧版管理员账号（已退役）',enabled=FALSE,sort_order=90
WHERE application_id=@mh_console AND code='account.manage';
