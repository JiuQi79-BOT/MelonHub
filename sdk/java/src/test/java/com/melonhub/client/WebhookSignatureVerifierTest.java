package com.melonhub.client;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 对应需求：R15、R27（见 doc/requirements.md）。 */
class WebhookSignatureVerifierTest {
    private static final String SECRET = "whsec_test";
    private static final String WRONG_SECRET = "other";
    private static final String BODY = "{\"type\":\"user.sessions.revoked\",\"applicationId\":2,\"data\":{\"externalId\":\"u1\"}}";
    private static final String WRONG_BODY = BODY.replace("u1", "u2");
    private static final long TOLERANCE = 300;
    private static final long CUSTOM_TOLERANCE = 60;
    private static final List<Long> OUTSIDE_TOLERANCE = List.of(-TOLERANCE - 1, TOLERANCE + 60);
    private static final List<String> MALFORMED = Arrays.asList(null, "", " ", "v1=abc", "t=abc,v1=def",
            "t=1760000000", "timestamp=1760000000,v1=abc", "t=1760000000,v1=abc,invalid");
    private static final long FIXTURE_TIMESTAMP = 1_760_000_000L;
    private static final String FIXTURE_SIGNATURE = "t=1760000000,v1=7e59220d52fc5a26523060227351303c3964605e13656212d91481ff6a05538d";

    @Test
    void signingMatchesTheHmacInteroperabilityFixture() {
        assertThat(WebhookSignatureVerifier.sign(SECRET, FIXTURE_TIMESTAMP, BODY)).isEqualTo(FIXTURE_SIGNATURE);
    }

    @Test
    void acceptsValidSignedBodyAndBothConfiguredAndDefaultWindows() {
        long now = Instant.now().getEpochSecond();
        assertThat(WebhookSignatureVerifier.verify(SECRET, WebhookSignatureVerifier.sign(SECRET, now, BODY), BODY)).isTrue();
        assertThat(WebhookSignatureVerifier.verify(SECRET,
                WebhookSignatureVerifier.sign(SECRET, now + TOLERANCE, BODY), BODY, TOLERANCE)).isTrue();
        assertThat(WebhookSignatureVerifier.verify(SECRET,
                WebhookSignatureVerifier.sign(SECRET, now + CUSTOM_TOLERANCE, BODY), BODY, CUSTOM_TOLERANCE)).isTrue();
    }

    @Test
    void rejectsPastAndFutureTimestampsOutsideTolerance() {
        long now = Instant.now().getEpochSecond();
        for (long offset : OUTSIDE_TOLERANCE) {
            assertThat(WebhookSignatureVerifier.verify(SECRET,
                    WebhookSignatureVerifier.sign(SECRET, now + offset, BODY), BODY)).isFalse();
        }
    }

    @Test
    void rejectsWrongSecretAndChangedRawBody() {
        long now = Instant.now().getEpochSecond();
        String correct = WebhookSignatureVerifier.sign(SECRET, now, BODY);
        String wrongKey = WebhookSignatureVerifier.sign(WRONG_SECRET, now, BODY);
        assertThat(WebhookSignatureVerifier.verify(SECRET, correct, WRONG_BODY)).isFalse();
        assertThat(WebhookSignatureVerifier.verify(SECRET, wrongKey, BODY)).isFalse();
    }

    @Test
    void rejectsEmptyMissingAndMalformedSignatureFields() {
        for (String header : MALFORMED) {
            assertThat(WebhookSignatureVerifier.verify(SECRET, header, BODY)).isFalse();
        }
    }
}
