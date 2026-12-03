package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class BasicTests extends LedgerCommandTestBase {

    @Test
    @DisplayName("ledger no such directory")
    void testLedgerNoSuchDirectory() {
        Path nosd = tempOutDir.resolve("no-such-dir");
        executeCommand(1, "ledger", "--out", nosd.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("ledger --out FILE")
    void testLedgerToFile() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeLedgerCommand(file, "-vv", "--account", "42");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("ledger --out FILE no such file")
    void testLedgerNoSuchFile() {
        Path file = tempOutDir.resolve("/no-such-dir/file.csv");
        executeCommand(
                1,
                "ledger",
                "--password:pw",
                mnyPassword,
                "--out",
                file.toString(),
                "--account",
                "42",
                mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("ledger")
    void testLedgerDefaultOut() throws IOException {
        executeLedgerCommand("-vv", "--out-template", "{account} Ledger");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines("Escrow Account Ledger.csv");
        assertThat(listOutDirContents())
                .hasSize(23)
                .contains(
                        "Escrow Account Ledger.csv",
                        "Home Loan Ledger.csv",
                        "Charlie & May’s Joint Inv (Cash) Ledger.csv");
    }

    @Test
    @DisplayName("ledger --format csv")
    void testLedgerCsvOut() throws IOException {
        executeLedgerCommand("-vv", "--format", "csv", "--out-template", "{account} Ledger");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines("Escrow Account Ledger.csv");
        assertThat(listOutDirContents())
                .hasSize(23)
                .contains(
                        "Escrow Account Ledger.csv",
                        "Home Loan Ledger.csv",
                        "Charlie & May’s Joint Inv (Cash) Ledger.csv");
    }

    @Test
    @DisplayName("ledger --format json")
    void testLedgerJsonOut() throws IOException {
        executeLedgerCommand("-vv", "--format", "json", "--out-template", "{account} Ledger");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines("Escrow Account Ledger.json");
        assertThat(listOutDirContents())
                .hasSize(23)
                .contains(
                        "Escrow Account Ledger.json",
                        "Home Loan Ledger.json",
                        "Charlie & May’s Joint Inv (Cash) Ledger.json");
    }

    @Test
    @DisplayName("ledger --format jsonl")
    void testLedgerJsonlOut() throws IOException {
        executeLedgerCommand("-vv", "--format", "jsonl", "--out-template", "{account} Ledger");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines("Escrow Account Ledger.jsonl");
        assertThat(listOutDirContents())
                .hasSize(23)
                .contains(
                        "Escrow Account Ledger.jsonl",
                        "Home Loan Ledger.jsonl",
                        "Charlie & May’s Joint Inv (Cash) Ledger.jsonl");
    }

    @Test
    @DisplayName("ledger --account 69")
    void testLedgerAccountAcct() throws IOException {
        executeLedgerCommand("-vv", "--account", "69");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines("ledger Escrow Account.csv");
        assertThat(listOutDirContents()).containsOnly("ledger Escrow Account.csv");
    }

    @Test
    @DisplayName("ledger --account 42 --account 69")
    void testLedgerAccountAcctTwo() throws IOException {
        executeLedgerCommand("-vv", "--account", "42", "--account", "69", "--out-template", "{account} Ledger");

        assertThat(stderr())
                .startsWith("Exporting ledger")
                .containsIgnoringNewLines("Escrow Account Ledger.csv", "Woodgrove Bank Checking Ledger.csv");
        assertThat(listOutDirContents())
                .containsOnly("Escrow Account Ledger.csv", "Woodgrove Bank Checking Ledger.csv");
    }

    @Test
    @DisplayName("ledger --out -")
    void testLedgerStdoutWithVerbose() {
        executeLedgerCommand(1, OUT_STDOUT, "-vv");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).isEqualTo("Error: Verbosity level must be quiet when output is to stdout.");
    }
}
