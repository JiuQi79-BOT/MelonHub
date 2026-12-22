package com.melonhub.rbac.requirements.a_org_app;

import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** One-time rehearsal of the locally prepared employee request batches on the guarded test schema. */
@EnabledIfSystemProperty(named = "melonhub.employee-import.rehearsal", matches = "true")
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class R02a_EmployeeSourceImportRehearsalTest {
    private static final String ACTOR = "employee-source-import-rehearsal";
    private static final int BATCH_SIZE = 100;
    private static final int PRECHECK_CHUNK_SIZE = 500;
    private static final int EXPECTED_BATCHES = 100, EXPECTED_EMPLOYEES = 10_000;
    private static final Path SOURCE = Path.of("..", ".local", "preflight", "user-import-batches");
    private static final String BATCH_FILE = "\\d{3}\\.json";

    @Autowired ObjectMapper mapper;
    @Autowired GovernanceUseCase governance;
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager transactionManager;
    private final List<Requests.UserImport> batches = new ArrayList<>();

    @BeforeEach void loadAndCheckSourceIds() throws Exception {
        Path directory = SOURCE.toAbsolutePath().normalize();
        ArrayList<Path> files = new ArrayList<Path>();
        try (Stream<Path> stream = Files.list(directory)) {
            stream.filter(file -> file.getFileName().toString().matches(BATCH_FILE))
                    .sorted()
                    .forEach(files::add);
        }
        assertThat(files).hasSize(EXPECTED_BATCHES);

        ArrayList<String> identifiers = new ArrayList<String>();
        for (Path batch : files) {
            Requests.UserImport body = mapper.readValue(batch.toFile(), Requests.UserImport.class);
            assertThat(body.users()).hasSize(BATCH_SIZE);
            for (Requests.UserImportRow row : body.users()) {
                assertThat(row.email()).isNull();
                assertThat(row.departmentCodes()).isEmpty();
                identifiers.add(row.externalId());
            }
            batches.add(body);
        }
        assertThat(identifiers.size()).isEqualTo(EXPECTED_EMPLOYEES);
        assertThat(new HashSet<>(identifiers).size()).isEqualTo(identifiers.size());

        for (int start = 0; start < identifiers.size(); start += PRECHECK_CHUNK_SIZE) {
            List<String> chunk = identifiers.subList(start, Math.min(start + PRECHECK_CHUNK_SIZE, identifiers.size()));
            assertThat(countUsers(chunk)).as("source usernames already present in the isolated test schema").isZero();
        }
    }

    @Test void importsEveryProfileBatchAndRollsEachBatchBack() {
        int imported = 0;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (Requests.UserImport body : batches) {
            List<String> batchIds = body.users().stream().map(Requests.UserImportRow::externalId).toList();
            Long counts = template.execute(status -> {
                status.setRollbackOnly();
                Map<String, Object> result = governance.importUsers(body, ACTOR);
                long created = ((Number) result.get("created")).longValue();
                long updated = ((Number) result.get("updated")).longValue();
                int failed = ((List<?>) result.get("failed")).size();
                assertThat(created).isEqualTo(BATCH_SIZE);
                assertThat(updated).isZero();
                assertThat(failed).isZero();

                assertThat(countUsers(batchIds)).isEqualTo(BATCH_SIZE);
                return created;
            });
            assertThat(counts).isEqualTo(BATCH_SIZE);
            assertThat(countUsers(batchIds)).isZero();
            imported += counts.intValue();
        }
        assertThat(imported).isEqualTo(EXPECTED_EMPLOYEES);
    }

    private long countUsers(List<String> identifiers) {
        String placeholders = String.join(",", Collections.nCopies(identifiers.size(), "?"));
        return db.queryForObject("SELECT COUNT(*) FROM users WHERE external_id IN (" + placeholders + ")",
                Long.class, identifiers.toArray());
    }
}
