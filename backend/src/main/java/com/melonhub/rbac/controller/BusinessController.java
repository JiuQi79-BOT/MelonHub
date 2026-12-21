package com.melonhub.rbac.controller;

import com.melonhub.rbac.dto.AuthorizationContracts.GlobalRequestInput;
import com.melonhub.rbac.security.ApplicationCaller;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 软件密钥仅确定请求所属应用。组织目录不产生角色或权限。 */
@RestController
@RequestMapping("/api/v1")
@lombok.RequiredArgsConstructor
public class BusinessController {
    private final RbacUseCase r;
    private final AuthorizationUseCase authorization;

    @GetMapping("/departments")
    Object departments(HttpServletRequest request) {
        ApplicationCaller.of(request);
        return r.departments(null);
    }

    @GetMapping("/departments/{dept}/users")
    Object users(@PathVariable long dept, HttpServletRequest request) {
        ApplicationCaller.of(request);
        return r.departmentUsers(dept);
    }

    @PostMapping("/global-access-requests")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> submitGlobalRequest(@Valid @RequestBody GlobalRequestInput input, HttpServletRequest request) {
        long id = authorization.requestGlobalRole(input, ApplicationCaller.of(request));
        return Map.of("id", id, "status", "PENDING");
    }
}
