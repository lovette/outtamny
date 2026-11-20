package io.github.lovette.outtamny.commands.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class NoPasswordTests extends SchemaCommandTestBase {

    @Test
    @DisplayName("schema quiet")
    void testQuiet() throws IOException {
        executeSchemaCommand();
        assertThat(stdout()).isEmpty();
        assertThat(listOutDirContents()).containsOnly("sunset-sample.sql");
    }

    @Test
    @DisplayName("schema --verbose")
    void testVerbose() throws IOException {
        executeSchemaCommand("-vv");
        assertThat(stdout()).isNotEmpty();
        assertThat(listOutDirContents()).containsOnly("sunset-sample.sql");
    }
}
