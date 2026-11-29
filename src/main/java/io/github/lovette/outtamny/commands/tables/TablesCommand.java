package io.github.lovette.outtamny.commands.tables;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.commands.SubcommandBase;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;

@Command(name = "tables", description = "List Money database table names.")
public class TablesCommand extends SubcommandBase implements Callable<Integer> {

    @Mixin
    @Nullable
    CommandUsageMixin usageMixin;

    @Parameters(index = "0", paramLabel = "MNYFILE", description = "Money data file (.mny).")
    @Nullable
    private Path mnyPath;

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    /** Subcommand entry point. */
    @Override
    public Integer call() throws IOException {
        if (mnyPath == null) {
            Objects.requireNonNull(spec);
            throw new ParameterException(spec.commandLine(), "Error: MNYFILE path must be specified.");
        }

        mnyPath = mnyPath.toAbsolutePath().normalize();
        if (!Files.isRegularFile(mnyPath)) {
            throw new FileNotFoundException("Error: '" + mnyPath + "': No such file.");
        }

        try (Database db = openMnyFile(mnyPath)) {
            for (String t_name : getMnyTableNames(db, null)) {
                stdOut().println(sqlNameQ(t_name));
            }

        } catch (InvalidCredentialsException _) {
            logger.error("Invalid password for the Money data file.");
            return 1;
        }

        return 0;
    }
}
