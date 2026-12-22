package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.junit.jupiter.api.Test;

class R31_DetectsMissingOperationsAndNestedShapeChangesIntegrationTest extends R31_ApiContractIntegrationFixture {
    @Test void detectsMissingOperationsAndNestedShapeChanges() throws Exception {
        ObjectNode before = NODES.objectNode(), after = NODES.objectNode();
        before.set(KEEP, mapper.readTree(ORIGINAL));
        before.set(REMOVED, NODES.arrayNode());
        after.set(KEEP, mapper.readTree(CHANGED));
        after.set(ADDED, NODES.objectNode());
        assertThat(compareContracts(before, before.deepCopy())).isEmpty();
        List<String> differences = compareContracts(before, after);
        assertThat(differences).hasSize(EXPECTED_CHANGES.size());
        for (String change : EXPECTED_CHANGES) {
            assertThat(differences).anyMatch(message -> message.startsWith(change));
        }
    }
}
