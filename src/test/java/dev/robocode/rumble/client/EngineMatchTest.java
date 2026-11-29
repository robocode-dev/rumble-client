package dev.robocode.rumble.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class EngineMatchTest {

    @Test
    @Tag("Unit")
    void aPinOfThisClientsEngineVersionRunsWithoutAWord() {
        assertEquals(Optional.empty(), EngineMatch.mismatch(2, 2));
        EngineMatch.require(EngineMatch.ENGINE);
    }

    @Test
    @Tag("Unit")
    void aNewerPinTellsTheContributorToPullTheNewestImageBeforeAnyBattle() {
        final String message = EngineMatch.mismatch(3, 2).orElseThrow();
        assertTrue(message.contains("engine behavior version 3") && message.contains("this client runs 2"), message);
        assertTrue(message.contains("docker pull ghcr.io/robocode-dev/rumble-client:latest"), message);
        assertThrows(EngineMatch.Mismatch.class, () -> EngineMatch.require(EngineMatch.ENGINE + 1));
    }

    @Test
    @Tag("Unit")
    void anOlderPinSaysTheRumbleHasNotMovedYet() {
        final String message = EngineMatch.mismatch(1, 2).orElseThrow();
        assertTrue(message.contains("has not moved to this version yet"), message);
        assertThrows(EngineMatch.Mismatch.class, () -> EngineMatch.require(EngineMatch.ENGINE - 1));
    }
}
