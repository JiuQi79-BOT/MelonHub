package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class DddApplicationLayerNeverBypassesDomainPortsUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-04 DDD 应用层（service.ddd.application）只能经领域仓储/网关端口访问基础设施，严禁直接依赖 DAO/Entity/Cache/Structured")
    void dddApplicationLayerNeverBypassesDomainPorts() throws IOException {
        List<Path> files = javaFilesUnder("service/ddd/application");
        assertThat(files).hasSizeGreaterThanOrEqualTo(10);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                boolean forbidden = imp.startsWith("com.melonhub.rbac.dao.")
                        || imp.startsWith("com.melonhub.rbac.entity.")
                        || imp.startsWith("com.melonhub.rbac.repository.")
                        || imp.startsWith("com.melonhub.rbac.cache.")
                        || imp.startsWith("com.melonhub.rbac.service.structured.")
                        || imp.startsWith("com.melonhub.rbac.service.ddd.infrastructure.");
                if (forbidden) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
