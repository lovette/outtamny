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
import io.github.lovette.outtamny.commands.dump.DumpCommand;
import io.github.lovette.outtamny.commands.schema.SchemaCommand;
import io.github.lovette.outtamny.commands.tables.TablesCommand;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Properties;
import org.apache.commons.io.output.WriterOutputStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Help.Ansi.Text;
import picocli.CommandLine.IExecutionExceptionHandler;
import picocli.CommandLine.IParameterExceptionHandler;
import picocli.CommandLine.IVersionProvider;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine.UnmatchedArgumentException;

@Command(
        name = "outtamny",
        versionProvider = App.PropertiesVersionProvider.class,
        description = "Gets your financial data outta a Microsoft Money data file.",
        subcommands = {
            DumpCommand.class,
            SchemaCommand.class,
            TablesCommand.class,
        })
public class App extends CommandBase implements Runnable {

    @Mixin
    @Nullable
    CommandUsageMixin usageMixin;

    // ScopeType.INHERIT allows option to be specified as both the App and
    // subcommands, e.g. 'outtamny -v schema' or 'outtamny schema -v'.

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
            order = 2,
            scope = CommandLine.ScopeType.INHERIT)
    @Nullable
    public String mnyPasswordInline;

    @Option(
            names = {"--password:file"},
            paramLabel = "FILE",
            description = "The file containing the password for the Money data file.",
            order = 2,
            scope = CommandLine.ScopeType.INHERIT)
    @Nullable
    public Path mnyPasswordFile;

    @Option(
            names = {"--password:env"},
            paramLabel = "ENVVAR",
            description = "The environment variable containing the password for the Money data file.",
            order = 2,
            scope = CommandLine.ScopeType.INHERIT)
    @Nullable
    public String mnyPasswordEnv;

    @Option(
            names = {"-v", "--verbose"},
            description = "Increase verbose level.",
            scope = CommandLine.ScopeType.INHERIT,
            order = 15)
    @SuppressFBWarnings("URF_UNREAD_FIELD")
    private boolean[] verbosity = new boolean[0];

    @Option(
            names = {"-V", "--version"},
            versionHelp = true,
            description = "Print version information and exit.",
            order = 20)
    boolean versionRequested;

    @Option(
            names = {"-h", "--help"},
            usageHelp = true,
            description = "Display this help and exit",
            order = 20)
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

        return cmd;
    }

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
