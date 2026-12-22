package com.melonhub.rbac.requirements.nfr_reliability;

import com.melonhub.rbac.config.DemoData;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

/** 独立用例。 */
class DisabledOrExistingDirectoryIsUntouchedTest extends GlobalDemoSeedFixture {
    @Test
    void disabledOrExistingDirectoryIsUntouched() {
        var users = mock(RbacUseCase.class);
        var global = mock(AuthorizationUseCase.class);
        new DemoData(users, global, false).run(null);
        verifyNoInteractions(users, global);
        when(users.departments(null)).thenReturn(List.of(Map.of("id", 1L)));
        new DemoData(users, global, true).run(null);
        verify(users).departments(null);
        verifyNoMoreInteractions(users, global);
    }
}
