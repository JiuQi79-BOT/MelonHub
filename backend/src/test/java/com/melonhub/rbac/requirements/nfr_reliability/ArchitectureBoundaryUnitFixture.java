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

/**
 * 架构边界自动化守护测试：
 * 1) controller / security / DemoData 只能依赖 service.port，禁止直接依赖 structured 或 ddd 实现；
 * 2) service.structured 必须纯粹，严禁引入 service.ddd 任何类型；
 * 3) service.ddd.domain 必须零框架纯 Java（严禁 Spring/JPA/Jackson/Servlet/DAO/Entity/DTO）；
 * 4) service.ddd.application 禁止直接访问 DAO、Entity、Repository、PermissionCache 或 service.structured。
 */
abstract class ArchitectureBoundaryUnitFixture {

    static final Path MAIN_ROOT = resolveMainJavaRoot();

    static Path resolveMainJavaRoot() {
        Path direct = Path.of("src/main/java/com/melonhub/rbac");
        if (Files.isDirectory(direct)) return direct;
        return Path.of("backend/src/main/java/com/melonhub/rbac");
    }

    static List<String> importsOf(Path file) throws IOException {
        ArrayList<String> imports = new ArrayList<String>();
        for (String line : Files.readAllLines(file)) {
            String trimmed = line.strip();
            if (trimmed.startsWith("import ")) {
                String target = trimmed.substring(7).replace("static ", "").replace(";", "").strip();
                imports.add(target);
            }
        }
        return imports;
    }

    static List<Path> javaFilesUnder(String relative) throws IOException {
        Path dir = MAIN_ROOT.resolve(relative);
        assertThat(Files.isDirectory(dir)).as("目录存在: " + dir).isTrue();
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

}
