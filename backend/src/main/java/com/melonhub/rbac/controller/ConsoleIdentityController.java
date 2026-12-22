package com.melonhub.rbac.controller;

import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/console")
public class ConsoleIdentityController {
    public record Login(@NotBlank @Size(max = 128) String username, @NotBlank @Size(max = 100) String password,
                        @Pattern(regexp = "\\d{6}") String mfaCode) {}

    private final ConsoleIdentityUseCase identity;
    private final AuthorizationUseCase authorization;

    public ConsoleIdentityController(ConsoleIdentityUseCase identity, AuthorizationUseCase authorization) {
        this.identity = identity;
        this.authorization = authorization;
    }

    @PostMapping("/login")
    ConsoleIdentityUseCase.Session login(@Valid @RequestBody Login body) {
        return identity.login(body.username(), body.password(), body.mfaCode());
    }

    @GetMapping("/me")
    ConsoleIdentityUseCase.Profile me(@RequestHeader(value = "Authorization", required = false) String header) {
        return identity.profile(header);
    }

    @GetMapping("/permissions")
    List<Permission> permissions(@RequestHeader(value = "Authorization", required = false) String header) {
        com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.Principal principal = identity.principal(header);
        if (!principal.permissions().allows("authorization.view")) throw ApiException.forbidden("未获授权查看平台权限配置");
        return authorization.permissions(principal.permissions().applicationId());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestHeader(value = "Authorization", required = false) String header) {
        identity.logout(header);
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void password(@RequestHeader(value = "Authorization", required = false) String header,
                  @Valid @RequestBody Requests.PasswordChange body) {
        identity.changePassword(header, body);
    }

    @PostMapping("/mfa/setup")
    java.util.Map<String, Object> mfaSetup(@RequestHeader(value = "Authorization", required = false) String header) {
        return identity.setupMfa(header);
    }

    @PostMapping("/mfa/confirm")
    java.util.Map<String, Object> mfaConfirm(@RequestHeader(value = "Authorization", required = false) String header,
                                              @Valid @RequestBody Requests.MfaCode body) {
        identity.confirmMfa(header, body.code());
        return java.util.Map.of("ok", true);
    }

    @PostMapping("/mfa/disable")
    java.util.Map<String, Object> mfaDisable(@RequestHeader(value = "Authorization", required = false) String header,
                                              @Valid @RequestBody Requests.MfaDisable body) {
        identity.disableMfa(header, body);
        return java.util.Map.of("ok", true);
    }
}
