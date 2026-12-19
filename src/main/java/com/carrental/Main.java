package com.carrental;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;

/** Program entry point: reads startup arguments, loads data, starts the prompt. */
public final class Main {

    static final String VERSION = "1.0.0";
    static final String LATE_FEE_VARIABLE = "CAR_RENTAL_LATE_FEE";
    static final double DEFAULT_LATE_FEE = 50.0;
    static final long AUTO_SAVE_SECONDS = 60;

    static final String USAGE = """
            DriveLog CLI - Terminal-Based Car Rental & Fleet Management System
            Usage: java -jar car-rental.jar [--data-dir <path>] [--help] [--version]

            Options:
              --data-dir <path>  folder for the JSON data files (default: ./data)
              --help             show this help and exit
              --version          show the version and exit

            Environment:
              CAR_RENTAL_LATE_FEE  late fee per day after the due date (default: 50.0)

            Exit codes: 0 = ok, 1 = data file problem, 2 = wrong usage.""";

    private Main() {
    }

    public static void main(String[] args) {
        int code = run(args, System.in, System.out, System.err, System.getenv());
        System.exit(code);
    }

    /** The whole program as a method, so tests can call it. Returns the exit code. */
    public static int run(String[] args, InputStream stdin, PrintStream out, PrintStream err,
                          Map<String, String> env) {
        // 1. Startup arguments
        Path dataDir = Path.of("data");
        try {
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--help", "-h" -> {
                        out.println(USAGE);
                        return 0;
                    }
                    case "--version" -> {
                        out.println("DriveLog CLI " + VERSION);
                        return 0;
                    }
                    case "--data-dir" -> {
                        if (i + 1 >= args.length) {
                            err.println("Error: --data-dir needs a path.");
                            return 2;
                        }
                        dataDir = Path.of(args[++i]);
                    }
                    default -> {
                        err.println("Error: unknown argument '" + args[i] + "'. Use --help.");
                        return 2;
                    }
                }
            }
        } catch (InvalidPathException e) {
            err.println("Error: invalid data directory: " + e.getMessage());
            return 2;
        }

        // 2. Setting from the environment (with a default)
        double lateFee = DEFAULT_LATE_FEE;
        String rawFee = env.get(LATE_FEE_VARIABLE);
        if (rawFee != null && !rawFee.isBlank()) {
            try {
                lateFee = Double.parseDouble(rawFee.trim());
            } catch (NumberFormatException e) {
                err.println("Error: " + LATE_FEE_VARIABLE + " must be a number, got '" + rawFee + "'.");
                return 2;
            }
            if (lateFee < 0 || Double.isNaN(lateFee) || Double.isInfinite(lateFee)) {
                err.println("Error: " + LATE_FEE_VARIABLE + " must not be negative.");
                return 2;
            }
        }

        // 3. Load data and start the application
        JsonRepository<Car, Long> cars;
        JsonRepository<Customer, Long> customers;
        JsonRepository<Rental, Long> rentals;
        try {
            cars = new JsonRepository<>(dataDir.resolve("cars.json"), Car.class, Car::id);
            customers = new JsonRepository<>(dataDir.resolve("customers.json"), Customer.class, Customer::id);
            rentals = new JsonRepository<>(dataDir.resolve("rentals.json"), Rental.class, Rental::id);
        } catch (IOException | RuntimeException e) {
            err.println("Error: cannot load data from " + dataDir.toAbsolutePath() + ": " + e.getMessage());
            return 1;
        }

        RentalService service = new RentalService(cars, customers, rentals, lateFee, Clock.systemDefaultZone());
        AutoSaver autoSaver = new AutoSaver(List.of(cars, customers, rentals), err);
        autoSaver.start(AUTO_SAVE_SECONDS);
        // If the JVM is stopped (Ctrl+C), still save the data.
        Thread shutdownHook = new Thread(autoSaver::stop, "shutdown-save");
        Runtime.getRuntime().addShutdownHook(shutdownHook);

        try {
            out.println("DriveLog CLI " + VERSION + ". Data folder: " + dataDir.toAbsolutePath());
            out.println("Type 'help' for commands, 'exit' to quit.");
            BufferedReader reader = new BufferedReader(new InputStreamReader(stdin, StandardCharsets.UTF_8));
            new Cli(service, out, err).run(reader);
            return 0;
        } catch (IOException e) {
            err.println("Error: cannot read input: " + e.getMessage());
            return 1;
        } finally {
            autoSaver.stop(); // final save + clean scheduler shutdown
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException ignored) {
                // JVM is already shutting down, the hook is running
            }
        }
    }
}
