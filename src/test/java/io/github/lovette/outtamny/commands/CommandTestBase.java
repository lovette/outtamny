package io.github.lovette.outtamny.commands;

import io.github.lovette.outtamny.AppTestBase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;

/** Base class for command-related tests that provides common setup and utility methods. */
public class CommandTestBase extends AppTestBase {

    protected static final Path OUT_STDOUT = Paths.get("-");

    // Path to test MNYFILE. Initialized in 'initMnyPath' before each test.
    // Test classes should @Override 'getMnyPath'.
    protected Path mnyPath;

    protected final String mnyPassword = "123@abc!";

    @BeforeEach
    void initMnyPath() {
        mnyPath = getMnyPath();
    }

    /**
     * Returns the path to the test MNYFILE.
     *
     * @return Path
     */
    protected Path getMnyPath() {
        return resourcePath("sunset-sample.mny");
    }

    /**
     * Builds the complete array of command-line arguments for the specified command, with the
     * command name as the first argument and the MNYFILE path at the end.
     *
     * @param command subcommand name
     * @param args additional command arguments
     * @return the complete array of command-line arguments
     */
    protected String[] buildCommandArgs(String command, String... args) {
        if (mnyPath == null) {
            throw new IllegalStateException("'mnyPath' must be set before calling 'buildCommandArgs'.");
        }

        Set<String> passwordArgs = Collections.emptySet();

        if (args != null) {
            passwordArgs =
                    Arrays.stream(args).filter(s -> s.startsWith("--password")).collect(Collectors.toUnmodifiableSet());
        }

        List<String> newArgs = new ArrayList<>();

        // Command name goes first
        newArgs.add(command);

        if (args != null) {
            Collections.addAll(newArgs, args);
        }

        if ("sunset-sample-pwd.mny".equals(mnyPath.getFileName().toString()) && passwordArgs.isEmpty()) {
            Collections.addAll(newArgs, "--password:pw", mnyPassword);
        }

        // MNYFILE goes last
        newArgs.add(mnyPath.toString());

        return newArgs.toArray(String[]::new);
    }

    /**
     * Lists the contents of the specified directory and optional sub-directory.
     *
     * @param rootOutDir the root output directory
     * @param subDir the sub-directory within the root output directory, or null for the root
     * @return a set of file and directory names. Directories are suffixed with a '/'.
     * @throws IOException if an I/O error occurs
     */
    protected List<String> listOutContents(Path rootOutDir, @Nullable Path subDir) throws IOException {
        List<String> dirFilesAndDirs = new ArrayList<>();

        Path listDirPath = (subDir != null) ? rootOutDir.resolve(subDir) : rootOutDir;

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(listDirPath)) {
            for (Path entry : stream) {
                if (Files.isDirectory(entry)) {
                    dirFilesAndDirs.add(entry.getFileName().toString() + "/");
                } else if (Files.isRegularFile(entry)) {
                    dirFilesAndDirs.add(entry.getFileName().toString());
                }
            }
        }

        dirFilesAndDirs.sort(null);

        return dirFilesAndDirs;
    }

    /**
     * Reads all lines from the specified file, stripping the BOM if present.
     *
     * @param path the path to the file
     * @return a list of lines from the file, with the BOM removed from the first line if it was present
     * @throws IOException if an I/O error occurs
     */
    public static List<String> readAllLines(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        String firstList = lines.getFirst();
        if (!lines.isEmpty() && firstList.startsWith("\uFEFF")) {
            lines.set(0, firstList.substring(1));
        }
        return lines;
    }

    /**
     * Reads the contents of the specified file as a string, stripping the BOM if present.
     *
     * @param path the path to the file
     * @return the contents of the file as a string, with the BOM removed if it was present
     * @throws IOException if an I/O error occurs
     */
    public static String readString(Path path) throws IOException {
        String content = Files.readString(path, StandardCharsets.UTF_8);
        if (content.startsWith("\uFEFF")) {
            return content.substring(1);
        }
        return content;
    }
}
