package com.melonhub.rbac.config;

import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.Set;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(10)
public class DemoData implements ApplicationRunner {
    private final RbacUseCase r;
    private final boolean enabled;
    private final AuthorizationUseCase authorization;
    public DemoData(RbacUseCase r, AuthorizationUseCase authorization, @Value("${melonhub.seed-demo}") boolean enabled) { this.authorization = authorization; this.r = r; this.enabled = enabled; }

    @Override @Transactional public void run(ApplicationArguments args) {
        if (!enabled || !r.departments(null).isEmpty()) return;
        String[][] departments = {{"研发中心","engineering"},{"产品设计部","product"},{"市场运营部","marketing"},{"财务部","finance"},{"人力资源部","hr"},{"客户服务部","support"}};
        ArrayList<Long> departmentIds = new ArrayList<Long>();
        for (String[] d : departments) departmentIds.add(r.department(new Requests.Department(d[0], d[1]), null, "system"));
        String[][] apps = {{"项目协作平台","project","项目管理与团队协作"},{"客户关系管理","crm","客户资料与销售管理"},{"企业 OA","oa","内部办公与流程协同"},{"财务管理系统","finance","企业财务与费用管理"},{"人力资源系统","hr","员工与人事管理"},{"知识库","wiki","企业知识与文档管理"},{"数据分析平台","analytics","数据报表与分析"},{"工单系统","ticket","问题反馈与服务管理"},{"采购管理","purchase","采购与供应商协同"},{"资产管理","assets","固定资产管理"},{"合同管理","contract","企业合同管理"},{"仓储管理","warehouse","仓储与库存管理"},{"营销平台","campaign","营销活动管理"},{"客户服务平台","service","客户服务管理"},{"研发效能平台","devops","研发流程管理"},{"代码托管","git","代码与仓库管理"},{"质量管理","quality","质量与测试管理"},{"供应链平台","supply","供应链管理"},{"会议管理","meeting","会议与预约管理"},{"邮件平台","mail","企业邮件管理"},{"文档中心","docs","共享文档管理"},{"培训平台","learning","员工培训管理"},{"考勤系统","attendance","员工考勤管理"},{"门户平台","portal","企业内部工作门户"}};
        ArrayList<Long> applicationIds = new ArrayList<Long>();
        for (String[] a : apps) applicationIds.add(((Number) r.application(new Requests.Application(a[0], a[1], a[2]), "system").get("id")).longValue());
        long dept = departmentIds.get(0), other = departmentIds.get(1), app = applicationIds.get(0);
        String[][] people = {{"陈明","chenming","chenming@company.com"},{"林雨晴","linyuqing","linyuqing@company.com"},{"张宇","zhangyu","zhangyu@company.com"},{"王晓","wangxiao","wangxiao@company.com"},{"李静","lijing","lijing@company.com"},{"周远","zhouyuan","zhouyuan@company.com"},{"赵悦","zhaoyue","zhaoyue@company.com"},{"刘洋","liuyang","liuyang@company.com"}};
        ArrayList<Long> userIds = new ArrayList<Long>();
        for (String[] u : people) userIds.add(r.user(new Requests.User(u[0], u[1], u[2], List.of(dept, other)), null, "system"));
        long login = authorization.savePermission(app, null,
                new PermissionInput(null, "project.login", "登录", PermissionKind.LOGIN, null, 0, true), "system").id();
        long read = authorization.savePermission(app, null,
                new PermissionInput(login, "project:read", "查看项目", PermissionKind.PAGE, null, 0, true), "system").id();
        long reader = authorization.saveRole(null,
                new RoleInput("project_reader", "项目读者", "全局角色", true, Set.of(), Set.of(read)), "system").id();
        for (long user : userIds) authorization.grant(user, reader, new GrantInput(null), "system");
    }
}
