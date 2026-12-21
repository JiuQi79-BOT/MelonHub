package com.melonhub.rbac.service.port.identity;

import com.melonhub.rbac.dao.RbacDao;
import java.time.Instant;
import java.util.List;

/** 课程业务审计的幂等写入和按部门范围分页读取。 */
public interface CourseAuditStore {
    record Event(long id, Instant createdAt, String actor, Long departmentId, String identityType,
                 String objectType, String objectId, String target, String detail) {}

    RbacDao.Page courseAuditEvents(String applicationCode, List<Long> departments, String actor, Long actorId,
                                 String target, Instant from, Instant to, int page, int pageSize);
    Event recordCourseAudit(long userId, long applicationId, Long departmentId, String requestId, String type,
                            String objectType, String objectId, String target, String before, String after);
}
