package io.github.lovette.outtamny;

import static io.github.lovette.outtamny.SharedUtils.formatIoError;
import static org.slf4j.Logger.ROOT_LOGGER_NAME;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.commands.accounts.AccountsCommand;
import io.github.lovette.outtamny.commands.categories.CategoriesCommand;
import io.github.lovette.outtamny.commands.dump.DumpCommand;
import io.github.lovette.outtamny.commands.ledger.LedgerCommand;
import io.github.lovette.outtamny.commands.payees.PayeesCommand;
import io.github.lovette.outtamny.commands.schema.SchemaCommand;
import io.github.lovette.outtamny.commands.tables.TablesCommand;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.io.output.WriterOutputStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Help.Ansi.Text;
import picocli.CommandLine.IExecutionExceptionHandler;
import picocli.CommandLine.IParameterExceptionHandler;
import picocli.CommandLine.IVersionProvider;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.ArgGroupSpec;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Model.OptionSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine.UnmatchedArgumentException;

@Command(
        name = "outtamny",
        versionProvider = App.PropertiesVersionProvider.class,
        description = "Gets your financial data outta a Microsoft Money data file.",
        subcommands = {
            LedgerCommand.class,
            AccountsCommand.class,
            CategoriesCommand.class,
            PayeesCommand.class,
            SchemaCommand.class,
            TablesCommand.class,
            DumpCommand.class,
        })
public class App extends CommandBase implements Runnable {

    @Mixin
    @Nullable
    CommandUsageMixin usageMixin;

    // ScopeType.INHERIT allows option to be specified as both the App and
    // subcommands, e.g. 'outtamny -v schema' or 'outtamny schema -v'.

    @ArgGroup(heading = "%nPassword Options:%n", validate = false, order = 15)
    public PasswordOptions passwordOptions = new PasswordOptions();

    public static class PasswordOptions {
        @Option(
                names = {"-p", "--password"},
                description = "Prompt for the password for the Money data file.",
                prompt = "Enter the password for the Money data file: ",
                interactive = true,
                order = 2,
                scope = CommandLine.ScopeType.INHERIT)
        @Nullable
        public String mnyPasswordPrompt;

        @Option(
                names = {"--password:pw"},
                paramLabel = "PASSWORD",
                description = "The password for the Money data file (may be visible in shell history).",
                order = 4,
                scope = CommandLine.ScopeType.INHERIT)
        @Nullable
        public String mnyPasswordInline;

        @Option(
                names = {"--password:file"},
                paramLabel = "FILE",
                description = "The file containing the password for the Money data file.",
                order = 6,
                scope = CommandLine.ScopeType.INHERIT)
        @Nullable
        public Path mnyPasswordFile;

        @Option(
                names = {"--password:env"},
                paramLabel = "ENVVAR",
                description = "The environment variable containing the password for the Money data file.",
                order = 8,
                scope = CommandLine.ScopeType.INHERIT)
        @Nullable
        public String mnyPasswordEnv;
    }

    @Option(
            names = {"-v", "--verbose"},
            description = "Increase verbose level.",
            scope = CommandLine.ScopeType.INHERIT,
            order = 20)
    @SuppressFBWarnings("URF_UNREAD_FIELD")
    private boolean[] verbosity = new boolean[0];

    @Option(
            names = {"-V", "--version"},
            versionHelp = true,
            description = "Print version information and exit.",
            order = 25)
    boolean versionRequested;

    @Option(
            names = {"-h", "--help"},
            usageHelp = true,
            description = "Display this help and exit",
            order = 30)
    private boolean helpRequested;

    /**
     * Reads the version information from file 'src/main/resources/version.properties'.
     */
    static class PropertiesVersionProvider implements IVersionProvider {
        @Override
        public String[] getVersion() throws Exception {
            Properties props = new Properties();
            try (InputStream is = getClass().getResourceAsStream("/version.properties")) {
                if (is != null) {
                    props.load(is);
                }
            }
            return new String[] {props.getProperty("version", "unknown")};
        }
    }

    /** Executes ONLY if the user runs `App` without any subcommand. */
    @Override
    public void run() {
        stdErr().println("Please specify a subcommand. Use --help for choices.");
    }

    /**
     * Entry point for the application.
     *
     * @param args the command-line arguments passed to the application.
     */
    public static void main(String[] args) {
        System.exit(createCommandLine().execute(args));
    }

    /**
     * Creates and configures the CommandLine instance for this application.
     *
     * @return the configured CommandLine instance for this application.
     */
    static CommandLine createCommandLine() {
        CommandLine cmd = new CommandLine(new App());
        IParameterExceptionHandler defaultParameterHandler = cmd.getParameterExceptionHandler();
        IExecutionExceptionHandler defaultExceptionHandler = cmd.getExecutionExceptionHandler();

        cmd.setCaseInsensitiveEnumValuesAllowed(true);

        cmd.setParameterExceptionHandler((ParameterException ex, String[] argsArray) -> {
            if (ex instanceof UnmatchedArgumentException uae) {
                PrintWriter writer = cmd.getErr();
                CommandSpec spec = cmd.getCommandSpec();

                String unrecognized = uae.getUnmatched().get(0);

                // Is error due to an unmatched argument like a misspelled command or standalone filename
                // an an unrecognized --option?
                if (unrecognized.startsWith("-")) {
                    return defaultParameterHandler.handleParseException(ex, argsArray);
                }

                writer.println("Error: Unknown command '" + unrecognized + "'.");
                writer.println("Possible commands are: " + cmd.getSubcommands().keySet());
                writer.printf("Try '%s --help' for more information.%n", spec.qualifiedName());

                return cmd.getExitCodeExceptionMapper() != null
                        ? cmd.getExitCodeExceptionMapper().getExitCode(ex)
                        : spec.exitCodeOnInvalidInput();
            }

            return defaultParameterHandler.handleParseException(ex, argsArray);
        });

        cmd.setExecutionExceptionHandler((Exception ex, CommandLine commandLine, ParseResult parseResult) -> {
            // Note: picocli handles 'ParameterException' separately, they do not trigger
            // this handler.

            return switch (ex) {
                case IOException ioe -> {
                    // Print an error message without a stack trace
                    Text errmsg = commandLine.getColorScheme().errorText("Error: " + formatIoError(ioe));
                    commandLine.getErr().println(errmsg);
                    yield commandLine.getCommandSpec().exitCodeOnExecutionException();
                }
                case UserFacingException ufe -> {
                    commandLine.getErr().println(commandLine.getColorScheme().errorText(ufe.getMessage()));
                    yield ufe.getExitCode();
                }
                default -> defaultExceptionHandler.handleExecutionException(ex, commandLine, parseResult);
            };
        });

        // This method is called after the command line is parsed (so all options and positional
        // parameters are assigned) but before the user-specified subcommand is executed.
        cmd.setExecutionStrategy((ParseResult parseResult) -> {
            CommandSpec spec = cmd.getCommandSpec();

            // Same logic as CommandBase.getVerbosityLevel()
            boolean[] verbosity = spec.findOption("verbose").getValue();

            Level level = switch (Verbosity.fromLevel(verbosity.length)) {
                case Verbosity.ERROR -> Level.ERROR; // default
                case Verbosity.WARN -> Level.WARN; // -v
                case Verbosity.INFO -> Level.INFO; // -vv
                case Verbosity.DEBUG -> Level.DEBUG; // -vvv
                case Verbosity.TRACE -> Level.TRACE; // -vvvv or more
            };

            directLogToWriter(cmd.getErr(), level);

            return new CommandLine.RunLast().execute(parseResult);
        });

        applyArgGroupToSubcommands(cmd, "%nPassword Options:%n");

        // Render options that are not assigned to an ArgGroup (--verbose, --help and others)
        // to the end of the Usage help.
        groupDefaultOptionsLast(cmd);

        return cmd;
    }

    /**
     * Applies the specified argument group, identified by its heading, to all subcommands of the given command.
     *
     * @param cmd The command line.
     * @param heading The heading of the argument group to be applied to the subcommands.
     */
    private static void applyArgGroupToSubcommands(CommandLine cmd, String heading) {
        CommandSpec spec = cmd.getCommandSpec();

        List<ArgGroupSpec> matchingArgGroups = spec.argGroups().stream()
                .filter(group -> heading.equals(group.heading()))
                .toList();

        if (matchingArgGroups.isEmpty()) {
            throw new IllegalArgumentException("No parent ArgGroup with heading: " + heading);
        }
        if (matchingArgGroups.size() > 1) {
            throw new IllegalArgumentException("Multiple parent ArgGroups with heading: " + heading);
        }

        ArgGroupSpec groupSpec = matchingArgGroups.get(0);

        Set<String> optionNames = groupSpec.args().stream()
                .filter(OptionSpec.class::isInstance)
                .map(arg -> ((OptionSpec) arg).longestName())
                .collect(Collectors.toSet());

        addArgGroupToSubcommand(cmd, groupSpec, optionNames);
    }

    /**
     * Recursively adds the specified argument group to all subcommands of the given parent command.
     * Only options that match the provided set of option names are included in the group.
     *
     * @param cmd The parent command line.
     * @param groupSpec The argument group specification to be added to the subcommands.
     * @param optionNames The set of option names that should be included in the argument group.
     */
    private static void addArgGroupToSubcommand(
            CommandLine parentCmd, ArgGroupSpec groupSpec, Set<String> optionNames) {

        for (CommandLine subCmd : parentCmd.getSubcommands().values()) {
            CommandSpec subSpec = subCmd.getCommandSpec();

            List<OptionSpec> matchingInherited = subSpec.options().stream()
                    .filter(OptionSpec::inherited)
                    .filter(opt -> optionNames.contains(opt.longestName()))
                    .toList();

            if (!matchingInherited.isEmpty()) {
                ArgGroupSpec.Builder groupBuilder = ArgGroupSpec.builder()
                        .heading(groupSpec.heading())
                        .order(groupSpec.order())
                        .validate(groupSpec.validate());

                for (OptionSpec opt : matchingInherited) {
                    groupBuilder.addArg(opt);
                }

                subSpec.addArgGroup(groupBuilder.build());
            }

            addArgGroupToSubcommand(subCmd, groupSpec, optionNames);
        }
    }

    /**
     * Groups the default options (those not assigned to an @ArgGroup) to appear last in the usage help.
     *
     * @param cmd The command line.
     */
    private static void groupDefaultOptionsLast(CommandLine cmd) {
        CommandSpec spec = cmd.getCommandSpec();

        // Prevent the default "Options:" heading from printing above the @ArgGroups
        spec.usageMessage().optionListHeading("");

        cmd.getHelpSectionMap().put(CommandLine.Model.UsageMessageSpec.SECTION_KEY_OPTION_LIST, help -> {
            StringBuilder sb = new StringBuilder();

            // 1. Render all @ArgGroup sections first
            sb.append(help.optionListGroupSections());

            // 2. Render ungrouped options ("Options:") last
            List<OptionSpec> ungrouped = spec.options().stream()
                    .filter(opt -> opt.group() == null && !opt.hidden())
                    .toList();

            if (!ungrouped.isEmpty()) {
                sb.append(String.format("%nOther Options:%n"));
                sb.append(help.optionListExcludingGroups(
                        ungrouped,
                        help.createDefaultLayout(),
                        help.createDefaultOptionSort(), // or null if sortOptions = false
                        help.parameterLabelRenderer()));
            }
            return sb.toString();
        });

        for (CommandLine sub : cmd.getSubcommands().values()) {
            groupDefaultOptionsLast(sub);
        }
    }

    /**
     * Directs log output to the specified writer at the given logging level.
     *
     * @param writer The writer to which log output will be directed.
     * @param level The logging level to be used for the output.
     */
    private static void directLogToWriter(Writer writer, Level level) {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();

        // Format as "[ERROR|WARN|DEBUG]: message" and simply "message" for INFO.
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(context);
        encoder.setPattern("%replace([%level]: ){'^\\[INFO\\]: ', ''}%msg%n");
        encoder.start();

        OutputStream outputStream;
        try {
            outputStream = WriterOutputStream.builder()
                    .setWriter(writer)
                    .setCharset(StandardCharsets.UTF_8)
                    .setWriteImmediately(true) // Flush after each write
                    .get();
        } catch (IOException e) {
            throw new AssertionError("Wrapping a PrintWriter cannot throw IOException", e);
        }

        OutputStreamAppender<ILoggingEvent> appender = new OutputStreamAppender<>();
        appender.setContext(context);
        appender.setName("PICOCLI_ERR");
        appender.setEncoder(encoder);
        appender.setOutputStream(outputStream);
        appender.start();

        // Replace default console appender with writer
        Logger rootLogger = context.getLogger(ROOT_LOGGER_NAME);
        rootLogger.detachAndStopAllAppenders();
        rootLogger.addAppender(appender);
        rootLogger.setLevel(level);
    }
}
