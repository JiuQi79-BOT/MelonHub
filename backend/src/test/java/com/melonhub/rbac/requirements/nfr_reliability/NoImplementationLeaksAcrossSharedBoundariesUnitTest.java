package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NoImplementationLeaksAcrossSharedBoundariesUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("公共代码与每个实现都只能看到本策略和公共契约，包括方法签名里的全限定引用")
    void noImplementationLeaksAcrossSharedBoundaries() throws IOException {
        List<String> violations = new ArrayList<>();
        Path sourcesRoot = MAIN_ROOT.getParent().getParent().getParent();
        List<Path> all;
        try (Stream<Path> files = Files.walk(sourcesRoot)) {
            all = files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
        }
        for (Path file : all) {
            String source = Files.readString(file);
            for (String strategy : List.of("structured", "ddd", "fullpower")) {
                if (!file.startsWith(MAIN_ROOT.resolve("service").resolve(strategy))
                        && source.contains("com.melonhub.rbac.service." + strategy + ".")) {
                    violations.add(MAIN_ROOT.relativize(file) + " -> " + strategy);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
