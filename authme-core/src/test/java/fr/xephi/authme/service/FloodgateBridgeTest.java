package fr.xephi.authme.service;

import fr.xephi.authme.TestHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

/**
 * Tests for {@link FloodgateBridge}.
 */
class FloodgateBridgeTest {

    @BeforeAll
    static void initLogger() {
        TestHelper.setupLogger();
    }

    @AfterEach
    void resetVerifier() {
        FloodgateBridge.setTestVerifier(null);
    }

    @Test
    void shouldFailClosedWhenFloodgateNotInstalled() {
        UUID forgedZeroMsbUuid = new UUID(0L, 123456789L);

        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(forgedZeroMsbUuid, ".Steve"), equalTo(false));
    }

    @Test
    void shouldRejectNullOrEmptyInputs() {
        FloodgateBridge.setTestVerifier((uuid, name) -> true);

        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(null, ".Steve"), equalTo(false));
        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(new UUID(0L, 1L), null), equalTo(false));
        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(new UUID(0L, 1L), ""), equalTo(false));
    }

    @Test
    void shouldDelegateToFloodgateVerifierWhenPresent() {
        UUID realBedrockUuid = new UUID(0L, 987654321L);
        UUID spoofedJavaUuid = UUID.randomUUID();

        FloodgateBridge.setTestVerifier((uuid, name) ->
            realBedrockUuid.equals(uuid) && ".BedrockUser".equalsIgnoreCase(name));

        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(realBedrockUuid, ".BedrockUser"), equalTo(true));
        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(realBedrockUuid, ".OtherUser"), equalTo(false));
        assertThat(FloodgateBridge.isVerifiedFloodgatePlayer(spoofedJavaUuid, ".BedrockUser"), equalTo(false));
    }
}
