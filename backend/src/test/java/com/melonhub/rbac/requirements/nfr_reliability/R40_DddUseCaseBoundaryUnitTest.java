package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** R40 检查 DDD 用例入口的职责。 */
class R40_DddUseCaseBoundaryUnitTest {
    private static final Path APPLICATION = Path.of("src/main/java/com/melonhub/rbac/service/ddd/application");
    private static final Pattern METHOD = Pattern.compile("(?m)^    public [^{}]*? (\\w+)\\([^{}]*?\\)\\s*(?:throws [^{}]+)?\\{([^{}]*)}");

    /** 所有同步用例的公开方法直接委托给本策略的协调对象。 */
    @Test
    void useCaseMethodsOnlyForward() throws Exception {
        try (java.util.stream.Stream<Path> paths = Files.walk(APPLICATION)) {
            List<Path> entries = paths.filter(path -> path.getFileName().toString().matches("Ddd.*Service\\.java")).toList();
            assertThat(entries).hasSize(15);
            for (Path entry : entries) {
                String source = Files.readString(entry);
                assertThat(source).as(entry.toString()).contains(" catalog;");
                METHOD.matcher(source).results().filter(method -> !(method.group(1) + ".java").equals(entry.getFileName().toString())).forEach(method ->
                        assertThat(method.group(2).strip()).as(entry + " " + method.group(1))
                                .matches("(?:return )?catalog\\." + method.group(1) + "\\([^;{}]*\\);"));
            }
        }
    }
}
