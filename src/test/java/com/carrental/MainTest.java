package com.carrental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

    @TempDir
    Path dir;

    /** Runs Main.run and collects exit code, stdout and stderr. */
    private record Result(int code, String out, String err) {
    }

    private Result run(String input, Map<String, String> env, String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Main.run(args, new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8), env);
        return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void helpPrintsUsageToStdoutWithExitCodeZero() {
        Result r = run("", Map.of(), "--help");
        assertEquals(0, r.code());
        assertTrue(r.out().contains("--data-dir"));
        assertTrue(r.err().isEmpty());
    }

    @Test
    void versionPrintsVersionWithExitCodeZero() {
        Result r = run("", Map.of(), "--version");
        assertEquals(0, r.code());
        assertTrue(r.out().contains(Main.VERSION));
    }

    @Test
    void unknownFlagGivesExitCodeTwoAndMessageOnStderr() {
        Result r = run("", Map.of(), "--nope");
        assertEquals(2, r.code());
        assertTrue(r.err().contains("--nope"));
        assertTrue(r.out().isEmpty());
    }

    @Test
    void missingDataDirValueGivesExitCodeTwo() {
        assertEquals(2, run("", Map.of(), "--data-dir").code());
    }

    @Test
    void invalidLateFeeVariableGivesExitCodeTwo() {
        Result r = run("exit\n", Map.of("CAR_RENTAL_LATE_FEE", "abc"), "--data-dir", dir.toString());
        assertEquals(2, r.code());
        assertTrue(r.err().contains("CAR_RENTAL_LATE_FEE"));
    }

    @Test
    void sessionWorksSavesDataAndSurvivesBadInput() throws Exception {
        String input = String.join("\n",
                "car add --plate \"34 ABC 1\" --brand Toyota --model Corolla --year 2020 --rate 40",
                "customer add --name \"Alice Smith\" --email alice@example.com --city Izmir",
                "car add --plate X --brand Y --model Z --year abc --rate 10", // bad number
                "car frobnicate",                                             // bad subcommand
                "totally unknown",                                            // bad command
                "customer add --name \"Unclosed",                             // bad quotes
                "rental rent --car 1 --customer 1 --days 2",
                "car search --brand toyota --available false",
                "history",
                "exit", "");
        Result r = run(input, Map.of(), "--data-dir", dir.toString());

        assertEquals(0, r.code());
        assertTrue(r.out().contains("car-rental> "));
        assertTrue(r.out().contains("Car 1 added."));
        assertTrue(r.out().contains("Customer 1 added."));
        assertTrue(r.out().contains("Rental 1 created."));
        assertTrue(r.out().contains("Toyota Corolla")); // search result
        assertTrue(r.out().contains("customer add --name \"Alice Smith\"")); // history entry
        // every mistake went to stderr and the session kept running
        assertTrue(r.err().contains("--year must be a whole number"));
        assertTrue(r.err().contains("Unknown subcommand"));
        assertTrue(r.err().contains("Unknown command"));
        assertTrue(r.err().contains("closing quote"));
        // data was saved on exit
        assertTrue(Files.readString(dir.resolve("cars.json")).contains("Toyota"));
        assertTrue(Files.exists(dir.resolve("customers.json")));
        assertTrue(Files.exists(dir.resolve("rentals.json")));
    }

    @Test
    void dataIsReloadedInTheNextSession() {
        run("car add --plate A1 --brand Toyota --model Yaris --year 2022 --rate 30\nexit\n", Map.of(),
                "--data-dir", dir.toString());
        Result second = run("car list\ncar add --plate A1 --brand X --model Y --year 2020 --rate 10\nexit\n",
                Map.of(), "--data-dir", dir.toString());
        assertTrue(second.out().contains("Toyota Yaris"));
        assertTrue(second.err().contains("already registered"));
    }

    @Test
    void tokenizerKeepsQuotedTextTogether() {
        assertEquals(List.of("customer", "add", "--name", "Alice Smith"),
                Options.tokenize("customer add --name \"Alice Smith\""));
    }
}
