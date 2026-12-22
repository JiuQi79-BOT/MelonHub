package com.melonhub.rbac.requirements.nfr_reliability;

import com.melonhub.rbac.config.DemoData;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class GlobalDemoSeedTest {
    @Test void disabledOrExistingDirectoryIsUntouched() {
        var users = mock(RbacUseCase.class);
        var global = mock(AuthorizationUseCase.class);
        new DemoData(users, global, false).run(null);
        verifyNoInteractions(users, global);
        when(users.departments(null)).thenReturn(List.of(Map.of("id", 1L)));
        new DemoData(users, global, true).run(null);
        verify(users).departments(null);
        verifyNoMoreInteractions(users, global);
    }

    @Test void seedCreatesOneRoleAcrossAllMembershipsAndOnlyGrantsTheProjectPermission() {
        var users = mock(RbacUseCase.class);
        var global = mock(AuthorizationUseCase.class);
        AtomicLong ids = new AtomicLong();
        when(users.department(any(), isNull(), eq("system"))).thenAnswer(call -> ids.incrementAndGet());
        when(users.application(any(), eq("system"))).thenAnswer(call -> Map.of("id", ids.incrementAndGet()));
        when(users.user(any(), isNull(), eq("system"))).thenAnswer(call -> ids.incrementAndGet());
        var login = mock(Permission.class);
        var page = mock(Permission.class);
        var role = mock(Role.class);
        when(login.id()).thenReturn(51L);
        when(page.id()).thenReturn(52L);
        when(role.id()).thenReturn(53L);
        when(global.savePermission(anyLong(), isNull(), any(), eq("system"))).thenReturn(login, page);
        when(global.saveRole(isNull(), any(), eq("system"))).thenReturn(role);
        new DemoData(users, global, true).run(null);
        verify(global).saveRole(isNull(), argThat(row -> row.parentIds().isEmpty()
                && row.permissionIds().equals(Set.of(52L))), eq("system"));
        verify(global, times(8)).grant(anyLong(), eq(53L), any(GrantInput.class), eq("system"));
        verify(global).savePermission(eq(7L), isNull(),
                argThat(row -> Objects.equals(row.parentId(), 51L) && row.kind() == PermissionKind.PAGE), eq("system"));
        assertThat(ids.get()).isEqualTo(38L);
    }
}
