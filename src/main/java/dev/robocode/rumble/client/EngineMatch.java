package dev.robocode.rumble.client;

import java.util.Optional;

/**
 * Compares the engine behavior version the Rumble pins with the one this client's Tank Royale engine runs. Results of
 * another behavior version are refused by the Rumble, and the engine refuses a battle under a pin it does not run, so a
 * client that differs must say so before its first battle instead of failing battle after battle.
 */
final class EngineMatch {

    /** The behavior version of the Tank Royale engine this client is built on. */
    static final int ENGINE = dev.robocode.tankroyale.common.rules.RuleDefaultsKt.CURRENT_BEHAVIOR_VERSION;

    private EngineMatch() {
    }

    /** What to tell the contributor when [pinned] differs from [engine], or nothing when they match. */
    static Optional<String> mismatch(final int pinned, final int engine) {
        if (pinned == engine) {
            return Optional.empty();
        }
        final String versions = "The Rumble runs engine behavior version " + pinned + " and this client runs " + engine
                + ", so no ranked battle can run.";
        return Optional.of(pinned > engine
                ? versions + " Pull the newest client image (docker pull ghcr.io/robocode-dev/rumble-client:latest) and run again."
                : versions + " The Rumble has not moved to this version yet; use the client image that matches it, or try again later.");
    }

    /** Raised before the first battle when the client cannot run under the Rumble's pin. */
    static final class Mismatch extends RuntimeException {
        Mismatch(final String message) {
            super(message);
        }
    }

    /** Stops before any battle when [pinned] differs from this client's engine. */
    static void require(final int pinned) {
        mismatch(pinned, ENGINE).ifPresent(message -> {
            throw new Mismatch(message);
        });
    }
}
