package dev.robocode.rumble.client;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Comparator;
import java.util.UUID;

/**
 * Command-line entry point for Tank Royale Rumble battle contribution.
 */
public final class RumbleClient {
    private static final String HELP_OPTION = "--help";
    private static final String VALIDATE_CONFIG_OPTION = "--validate-config";
    private static final String CHECK_RUNTIMES_OPTION = "--check-runtimes";
    private static final String SYNCHRONIZE_OPTION = "--sync";
    private static final String RUN_OPTION = "--run";
    private static final String SUBMIT_OPTION = "--submit";
    private static final Path DEFAULT_CONFIGURATION_PATH = Path.of("rumble-client.json");

    private RumbleClient() {
    }

    /**
     * Starts the Rumble client command-line interface.
     *
     * @param arguments command-line arguments.
     */
    public static void main(final String[] arguments) {
        try {
            run(arguments, System.out);
        } catch (EngineMatch.Mismatch mismatch) {
            System.err.println("Error: " + mismatch.getMessage());
            System.exit(1);
        } catch (IllegalArgumentException | IOException exception) {
            System.err.println("Error: " + exception.getMessage());
            System.err.println("Run with --help for usage.");
            System.exit(1);
        }
    }

    static void run(final String[] arguments, final PrintStream output) throws IOException {
        run(arguments, output, new RuntimePrerequisiteChecker()::check);
    }

    static void run(final String[] arguments, final PrintStream output, final RuntimeCheck runtimeCheck)
            throws IOException {
        if (arguments.length == 0 || hasOnlyArgument(arguments, HELP_OPTION)) {
            printHelp(output);
            return;
        }

        if (hasOnlyArgument(arguments, CHECK_RUNTIMES_OPTION)) {
            printRuntimeReport(runtimeCheck.check(), output);
            return;
        }

        if (arguments.length > 2
                || (!arguments[0].equals(VALIDATE_CONFIG_OPTION) && !arguments[0].equals(SYNCHRONIZE_OPTION)
                && !arguments[0].equals(RUN_OPTION) && !arguments[0].equals(SUBMIT_OPTION))) {
            throw new IllegalArgumentException(
                    "Expected --validate-config [path], --check-runtimes, --sync [path], --run [path], --submit [path], or --help");
        }

        final Path configurationPath = arguments.length == 2 ? Path.of(arguments[1]) : DEFAULT_CONFIGURATION_PATH;
        final ClientConfiguration configuration = new ClientConfigurationLoader().load(configurationPath);
        if (arguments[0].equals(SUBMIT_OPTION) && !configuration.mode().permitsRankedJournal()) {
            throw new IllegalArgumentException("Practice mode has no ranked journal to submit; submit requires ranked mode");
        }
        if (arguments[0].equals(SYNCHRONIZE_OPTION) || arguments[0].equals(RUN_OPTION)
                || arguments[0].equals(SUBMIT_OPTION)) {
            final GitRepositoryReader repositoryReader = new GitRepositoryReader();
            final RumbleSnapshot snapshot = new RumbleSynchronizer(repositoryReader).synchronize(configuration);
            if (arguments[0].equals(RUN_OPTION)) {
                // A client of another engine version would fail every battle; it says so once, before the first.
                EngineMatch.require(snapshot.engine().behaviorVersion());
                final PreparedBotCache botCache = new BotCachePreparer(repositoryReader).prepare(snapshot, configuration);
                final boolean ranked = configuration.mode().permitsRankedJournal();
                final RankedJournal journal = ranked ? new RankedJournal(configuration.workDirectory()) : null;
                final int quarantined = ranked ? journal.quarantineObsolete(snapshot.engine().behaviorVersion()).size() : 0;
                final GameType gameType = configuration.gameTypes().stream()
                        .min(Comparator.comparing(GameType::contractName)).orElseThrow();
                final BattleSelection selection = new RankedBattleSelector().select(snapshot, configuration, gameType,
                        UUID.randomUUID().getMostSignificantBits());
                final RankedBattleRecord record = new RankedBattleExecution(new RunnerBattleExecutor(),
                        Clock.systemUTC(), UUID::randomUUID).execute(selection, botCache, snapshot, configuration,
                        clientVersion());
                if (ranked) {
                    journal.append(record);
                }
                if (quarantined > 0) {
                    output.printf("Quarantined %d records from an obsolete behavior-version epoch.%n", quarantined);
                }
                output.printf("Completed %s %s battle %s; replay evidence is retained at %s.%n",
                        configuration.mode().displayName(), record.gameType(), record.battleId(),
                        configuration.workDirectory().resolve("evidence"));
                return;
            }
            if (arguments[0].equals(SUBMIT_OPTION)) {
                final RankedJournal journal = new RankedJournal(configuration.workDirectory());
                final int quarantined = journal.quarantineObsolete(snapshot.engine().behaviorVersion()).size();
                final SubmissionReport report = new IssueOpsSubmission(new GitHubIssueOpsTransport(
                        System.getenv("RUMBLE_CLIENT_TOKEN")), Clock.systemUTC(),
                        configuration.workDirectory().resolve("submissions")).submit(journal, snapshot);
                output.printf("Observed %d accepted result receipts.%n", report.receipts().size());
                for (final PreparedPost post : report.waiting()) {
                    output.printf("Batch of %d results is ready to post.%n", post.batch().battleIds().size());
                    output.printf("  1. Open this address while signed in to GitHub: %s%n", post.formAddress());
                    output.printf("  2. Paste the whole content of %s into the batch field and press Create.%n",
                            post.file());
                    output.println("  3. Run --submit again later to collect the receipt.");
                }
                if (quarantined > 0) {
                    output.printf("Quarantined %d records from an obsolete behavior-version epoch.%n", quarantined);
                }
                return;
            }
            final PreparedBotCache botCache = new BotCachePreparer(repositoryReader).prepare(snapshot, configuration);
            output.printf("Synchronized %s at %s.%n", snapshot.canonicalDataRepository(), snapshot.dataRevision());
            output.printf("Accepted behavior version %d, cached %d active bots at %s, and advice for %d game types.%n",
                    snapshot.engine().behaviorVersion(), botCache.bots().size(), botCache.sourceCommit(),
                    snapshot.advice().size());
            EngineMatch.mismatch(snapshot.engine().behaviorVersion(), EngineMatch.ENGINE).ifPresent(output::println);
            return;
        }
        output.printf("Configuration %s is valid for %s mode.%n", configurationPath, configuration.mode().displayName());
    }

    private static boolean hasOnlyArgument(final String[] arguments, final String option) {
        return arguments.length == 1 && arguments[0].equals(option);
    }

    private static void printHelp(final PrintStream output) {
        output.println("Tank Royale Rumble Client");
        output.println("Usage: rumble-client --validate-config [path]");
        output.println("       rumble-client --check-runtimes");
        output.println("       rumble-client --sync [path]");
        output.println("       rumble-client --run [path]");
        output.println("       rumble-client --submit [path]");
        output.println("       rumble-client --help");
        output.println();
        output.println("Use --validate-config to check a local ranked or practice configuration.");
        output.println("Use --check-runtimes to verify native Java, .NET, Python, and Node.js prerequisites.");
        output.println("Use --sync to validate the current snapshot and prepare its immutable bot cache, in ranked or practice mode.");
        output.println("Use --run to execute one battle and retain its local replay evidence, in ranked or practice mode.");
        output.println("Use --submit to prepare pending ranked records for the result form and collect receipts, with no credential; ranked mode only.");
    }

    private static void printRuntimeReport(final RuntimeReport report, final PrintStream output) {
        for (final RuntimeStatus status : report.statuses()) {
            output.printf("%s %s (required %s): %s%n", status.available() ? "OK" : "MISSING",
                    status.name(), status.required().display(), status.detail());
        }
        if (!report.ready()) {
            throw new IllegalArgumentException(
                    "Install the missing native prerequisites or use the recommended Docker distribution");
        }
    }

    @FunctionalInterface
    interface RuntimeCheck {
        RuntimeReport check() throws IOException;
    }

    private static String clientVersion() {
        final String version = RumbleClient.class.getPackage().getImplementationVersion();
        return version == null ? "development" : version;
    }
}
