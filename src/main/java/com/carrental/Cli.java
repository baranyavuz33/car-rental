package com.carrental;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The interactive prompt: reads a line, runs the command, prints the result. */
public class Cli {

    private static final String PROMPT = "car-rental> ";
    private static final int HISTORY_SIZE = 20;

    static final String HELP = """
            Commands:
              car add --plate P --brand B --model M --year Y --rate R
              car list
              car find --id N
              car update --id N [--plate P] [--brand B] [--model M] [--year Y] [--rate R]
              car delete --id N
              car search [--brand B] [--available true|false] [--max-rate R]

              customer add --name N --email E --city C
              customer list
              customer find --id N
              customer update --id N [--name N] [--email E] [--city C]
              customer delete --id N
              customer search [--name N] [--city C]

              rental rent --car N --customer N --days D
              rental return --id N [--date YYYY-MM-DD]
              rental list
              rental find --id N

              report overdue
              report top-cars
              report customers-by-city
              report export overdue --file FILE.csv

              help       show this text
              history    show the last commands of this session
              exit       save and quit
            Use quotes for values with spaces, for example: --name "Alice Smith".""";

    private final RentalService service;
    private final PrintStream out;
    private final PrintStream err;
    // Deque: new commands are added at the end, the oldest one is removed from the front.
    private final Deque<String> history = new ArrayDeque<>();

    public Cli(RentalService service, PrintStream out, PrintStream err) {
        this.service = service;
        this.out = out;
        this.err = err;
    }

    /** Runs the prompt loop until "exit" or end of input. */
    public void run(BufferedReader in) throws IOException {
        while (true) {
            out.print(PROMPT);
            out.flush();
            String line = in.readLine();
            if (line == null) { // end of input (Ctrl+D / Ctrl+Z)
                out.println();
                return;
            }
            if (!execute(line)) {
                return;
            }
        }
    }

    /** Runs one command line. Returns false when the user wants to quit. Never throws. */
    public boolean execute(String line) {
        try {
            List<String> tokens = Options.tokenize(line);
            if (tokens.isEmpty()) {
                return true;
            }
            remember(line.trim());
            return dispatch(tokens);
        } catch (RentalException | IllegalArgumentException e) {
            err.println("Error: " + e.getMessage());
        } catch (IOException e) {
            err.println("Error: file problem: " + e.getMessage());
        } catch (RuntimeException e) {
            err.println("Unexpected error: " + e);
        }
        return true;
    }

    private void remember(String line) {
        history.addLast(line);
        if (history.size() > HISTORY_SIZE) {
            history.removeFirst();
        }
    }

    private boolean dispatch(List<String> t) throws IOException {
        String command = t.get(0).toLowerCase(Locale.ROOT);
        switch (command) {
            case "help" -> out.println(HELP);
            case "history" -> printHistory();
            case "exit", "quit" -> {
                return false;
            }
            case "car" -> car(t);
            case "customer" -> customer(t);
            case "rental" -> rental(t);
            case "report" -> report(t);
            default -> throw new IllegalArgumentException("Unknown command '" + t.get(0) + "'. Type 'help'.");
        }
        return true;
    }

    private void printHistory() {
        if (history.isEmpty()) {
            out.println("No commands yet.");
            return;
        }
        int number = 1;
        for (String entry : history) {
            out.println(number++ + "  " + entry);
        }
    }

    // ---------------------------------------------------------------- car

    private void car(List<String> t) {
        switch (subcommand(t, "car", "add|list|find|update|delete|search")) {
            case "add" -> {
                Options o = Options.parse(t, 2, Set.of("plate", "brand", "model", "year", "rate"));
                Car car = service.addCar(o.requiredText("plate"), o.requiredText("brand"),
                        o.requiredText("model"), o.requiredInt("year"), o.requiredDouble("rate"));
                out.println("Car " + car.id() + " added.");
            }
            case "list" -> {
                Options.parse(t, 2, Set.of());
                printAll(service.listCars().stream().map(Cli::describe).toList(), "No cars.");
            }
            case "find" -> {
                Options o = Options.parse(t, 2, Set.of("id"));
                long id = o.requiredLong("id");
                out.println(describe(service.findCar(id).orElseThrow(
                        () -> new RentalException("Car " + id + " not found."))));
            }
            case "update" -> {
                Options o = Options.parse(t, 2, Set.of("id", "plate", "brand", "model", "year", "rate"));
                long id = o.requiredLong("id");
                Car old = service.findCar(id).orElseThrow(() -> new RentalException("Car " + id + " not found."));
                Car changed = new Car(id,
                        o.text("plate").orElse(old.plateNumber()),
                        o.text("brand").orElse(old.brand()),
                        o.text("model").orElse(old.model()),
                        o.optInt("year").orElse(old.year()),
                        o.optDouble("rate").orElse(old.dailyRate()),
                        old.available());
                service.updateCar(changed);
                out.println("Car " + id + " updated.");
            }
            case "delete" -> {
                Options o = Options.parse(t, 2, Set.of("id"));
                long id = o.requiredLong("id");
                service.deleteCar(id);
                out.println("Car " + id + " deleted.");
            }
            case "search" -> {
                Options o = Options.parse(t, 2, Set.of("brand", "available", "max-rate"));
                List<Car> found = service.searchCars(o.text("brand").orElse(null),
                        o.optBoolean("available").orElse(null), o.optDouble("max-rate").orElse(null));
                printAll(found.stream().map(Cli::describe).toList(), "No cars match.");
            }
            default -> throw unknownSub("car", t.get(1), "add|list|find|update|delete|search");
        }
    }

    // ----------------------------------------------------------- customer

    private void customer(List<String> t) {
        switch (subcommand(t, "customer", "add|list|find|update|delete|search")) {
            case "add" -> {
                Options o = Options.parse(t, 2, Set.of("name", "email", "city"));
                Customer c = service.addCustomer(o.requiredText("name"), o.requiredText("email"),
                        o.requiredText("city"));
                out.println("Customer " + c.id() + " added.");
            }
            case "list" -> {
                Options.parse(t, 2, Set.of());
                printAll(service.listCustomers().stream().map(Cli::describe).toList(), "No customers.");
            }
            case "find" -> {
                Options o = Options.parse(t, 2, Set.of("id"));
                long id = o.requiredLong("id");
                out.println(describe(service.findCustomer(id).orElseThrow(
                        () -> new RentalException("Customer " + id + " not found."))));
            }
            case "update" -> {
                Options o = Options.parse(t, 2, Set.of("id", "name", "email", "city"));
                long id = o.requiredLong("id");
                Customer old = service.findCustomer(id)
                        .orElseThrow(() -> new RentalException("Customer " + id + " not found."));
                service.updateCustomer(new Customer(id, o.text("name").orElse(old.name()),
                        o.text("email").orElse(old.email()), o.text("city").orElse(old.city())));
                out.println("Customer " + id + " updated.");
            }
            case "delete" -> {
                Options o = Options.parse(t, 2, Set.of("id"));
                long id = o.requiredLong("id");
                service.deleteCustomer(id);
                out.println("Customer " + id + " deleted.");
            }
            case "search" -> {
                Options o = Options.parse(t, 2, Set.of("name", "city"));
                List<Customer> found = service.searchCustomers(o.text("name").orElse(null),
                        o.text("city").orElse(null));
                printAll(found.stream().map(Cli::describe).toList(), "No customers match.");
            }
            default -> throw unknownSub("customer", t.get(1), "add|list|find|update|delete|search");
        }
    }

    // ------------------------------------------------------------- rental

    private void rental(List<String> t) {
        switch (subcommand(t, "rental", "rent|return|list|find")) {
            case "rent" -> {
                Options o = Options.parse(t, 2, Set.of("car", "customer", "days"));
                Rental r = service.rent(o.requiredLong("car"), o.requiredLong("customer"), o.requiredInt("days"));
                out.println("Rental " + r.id() + " created. Due date: " + r.dueDate()
                        + ". Total fee: " + money(r.totalFee()));
            }
            case "return" -> {
                Options o = Options.parse(t, 2, Set.of("id", "date"));
                LocalDate date = o.opt("date", LocalDate::parse, "a date like 2027-01-04").orElse(service.today());
                Rental r = service.returnCar(o.requiredLong("id"), date);
                out.println("Rental " + r.id() + " returned on " + r.returnDate() + ". Late fee: "
                        + money(r.lateFee()));
            }
            case "list" -> {
                Options.parse(t, 2, Set.of());
                printAll(service.listRentals().stream().map(Cli::describe).toList(), "No rentals.");
            }
            case "find" -> {
                Options o = Options.parse(t, 2, Set.of("id"));
                long id = o.requiredLong("id");
                out.println(describe(service.findRental(id).orElseThrow(
                        () -> new RentalException("Rental " + id + " not found."))));
            }
            default -> throw unknownSub("rental", t.get(1), "rent|return|list|find");
        }
    }

    // ------------------------------------------------------------- report

    private void report(List<String> t) throws IOException {
        switch (subcommand(t, "report", "overdue|top-cars|customers-by-city|export")) {
            case "overdue" -> {
                Options.parse(t, 2, Set.of());
                printAll(Reports.overdue(service.listRentals(), service.today()).stream()
                        .map(r -> describe(r) + " | " + ChronoUnit.DAYS.between(r.dueDate(), service.today())
                                + " day(s) overdue")
                        .toList(), "No overdue rentals.");
            }
            case "top-cars" -> {
                Options.parse(t, 2, Set.of());
                int[] rank = {1};
                printAll(Reports.topCars(service.listRentals()).stream()
                        .map(e -> rank[0]++ + ". " + carName(e.getKey()) + " - " + e.getValue() + " rental(s)")
                        .toList(), "No rentals yet.");
            }
            case "customers-by-city" -> {
                Options.parse(t, 2, Set.of());
                printAll(Reports.customersByCity(service.listCustomers()).stream()
                        .map((Map.Entry<String, Long> e) -> e.getKey() + ": " + e.getValue() + " customer(s)")
                        .toList(), "No customers yet.");
            }
            case "export" -> {
                if (t.size() < 3 || !t.get(2).equals("overdue")) {
                    throw new IllegalArgumentException("Usage: report export overdue --file FILE.csv");
                }
                Options o = Options.parse(t, 3, Set.of("file"));
                Path file = Path.of(o.requiredText("file"));
                int rows = Reports.exportOverdueCsv(service.listRentals(), service.today(), file);
                out.println("Exported " + rows + " overdue rental(s) to " + file.toAbsolutePath());
            }
            default -> throw unknownSub("report", t.get(1), "overdue|top-cars|customers-by-city|export");
        }
    }

    // ------------------------------------------------------------ helpers

    private static String subcommand(List<String> t, String command, String choices) {
        if (t.size() < 2) {
            throw new IllegalArgumentException("Missing subcommand. Usage: " + command + " " + choices);
        }
        return t.get(1).toLowerCase(Locale.ROOT);
    }

    private static IllegalArgumentException unknownSub(String command, String sub, String choices) {
        return new IllegalArgumentException("Unknown subcommand '" + sub + "'. Usage: " + command + " " + choices);
    }

    private void printAll(List<String> lines, String emptyMessage) {
        if (lines.isEmpty()) {
            out.println(emptyMessage);
        } else {
            lines.forEach(out::println);
        }
    }

    private String carName(long carId) {
        return service.findCar(carId)
                .map(c -> c.brand() + " " + c.model() + " (" + c.plateNumber() + ")")
                .orElse("Car " + carId + " (deleted)");
    }

    private static String money(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String describe(Car c) {
        return String.format(Locale.ROOT, "Car %d | %s | %s %s | %d | %.2f/day | %s", c.id(), c.plateNumber(),
                c.brand(), c.model(), c.year(), c.dailyRate(), c.available() ? "available" : "rented");
    }

    private static String describe(Customer c) {
        return String.format(Locale.ROOT, "Customer %d | %s | %s | %s", c.id(), c.name(), c.email(), c.city());
    }

    private static String describe(Rental r) {
        return String.format(Locale.ROOT, "Rental %d | car %d | customer %d | %s -> due %s | returned %s | fee %.2f | late fee %.2f",
                r.id(), r.carId(), r.customerId(), r.startDate(), r.dueDate(),
                r.returnDate() == null ? "-" : r.returnDate().toString(), r.totalFee(), r.lateFee());
    }
}
