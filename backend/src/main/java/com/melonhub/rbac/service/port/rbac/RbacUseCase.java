package com.melonhub.rbac.service.port.rbac;

import com.melonhub.rbac.service.port.audit.AuditWriter;
import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 核心 RBAC 授权管理用例端口，由结构化实现和 DDD 实现共同履行。
 */
public interface RbacUseCase extends AuditWriter {
    ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static Map<String, Object> page(List<Map<String, Object>> items, long total, int number, int size) {
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("items", items);
        result.put("total", total);
        result.put("page", number);
        result.put("size", size);
        return result;
    }

    Map<String, Object> health();

    List<Map<String, Object>> departments(Collection<Long> visible);

    long department(Requests.Department body, Long id, String actor);

    void deleteDepartment(long id, String actor);

    List<Map<String, Object>> applications(Collection<Long> visible);

    Map<String, Object> application(Requests.Application body, String actor);

    long updateApplication(long id, Requests.Application body, String actor);

    void applicationStatus(long id, boolean enabled, String actor);

    void deleteApplication(long id, String actor);

    List<Map<String, Object>> keys(long app);

    Map<String, Object> createKey(long app, Requests.ApiKey body, String actor);

    void revokeKey(long app, long key, String actor);

    String rotateKey(long app, String actor);

    Map<String, Object> users(String keyword, Long department, Boolean enabled, Collection<Long> visibleDepartments, int page, int size);

    List<Map<String, Object>> departmentUsers(long dept);

    default long user(Requests.User body, Long id, String actor) {
        return user(body, id, actor, null);
    }

    long user(Requests.User body, Long id, String actor, Collection<Long> scope);

    default void userStatus(long id, boolean enabled, String actor) {
        userStatus(id, enabled, actor, null);
    }

    void userStatus(long id, boolean enabled, String actor, Collection<Long> scope);

    void deleteUser(long id, String actor, Collection<Long> scope);

    String lockOwnedUser(long id, Collection<Long> scope);

    int revokeUserSessions(long id, String actor, Collection<Long> scope);

    void applicationRateLimit(long id, Integer perSecond, String actor);

    Map<String, Object> events(Long dept, Long app, Visibility visible, String actor, String action, String keyword,
                               LocalDate from, LocalDate to, int page, int size);

    /** 仅供有用户管理权且覆盖该用户全部部门的操作员单条查看。 */
    record Contact(String name, String telephone) {}
    Contact contact(long id, Visibility visible);

    record RbacCommand(String keyword, Long department, Boolean enabled, Collection<Long> visibleDepartments, int page, int size) {}
    record RbacResult(Map<String, Object> value) {}

    default RbacResult execute(RbacCommand command) {
        return new RbacResult(users(command.keyword(), command.department(), command.enabled(),
                command.visibleDepartments(), command.page(), command.size()));
    }
}
