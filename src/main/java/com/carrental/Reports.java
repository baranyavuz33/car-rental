package com.carrental;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Reports built only with Java Streams, plus the CSV export. */
public final class Reports {

    private Reports() {
    }

    /** Active rentals that are past their due date, oldest due date first. */
    public static List<Rental> overdue(List<Rental> rentals, LocalDate today) {
        return rentals.stream()
                .filter(r -> r.overdueOn(today))
                .sorted(Comparator.comparing(Rental::dueDate).thenComparing(Rental::id))
                .toList();
    }

    /** Pairs of (carId, number of rentals), most rented first. */
    public static List<Map.Entry<Long, Long>> topCars(List<Rental> rentals) {
        Map<Long, Long> countPerCar = rentals.stream()
                .collect(Collectors.groupingBy(Rental::carId, Collectors.counting()));
        return countPerCar.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.<Long, Long>comparingByKey()))
                .toList();
    }

    /** Pairs of (city, number of customers), biggest city first. */
    public static List<Map.Entry<String, Long>> customersByCity(List<Customer> customers) {
        Map<String, Long> countPerCity = customers.stream()
                .collect(Collectors.groupingBy(Customer::city, Collectors.counting()));
        return countPerCity.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.<String, Long>comparingByKey()))
                .toList();
    }

    /** Writes the overdue rentals to a CSV file. Returns the number of data rows. */
    public static int exportOverdueCsv(List<Rental> rentals, LocalDate today, Path file) throws IOException {
        List<Rental> rows = overdue(rentals, today);
        Path absolute = file.toAbsolutePath();
        Files.createDirectories(absolute.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(absolute)) {
            writer.write("rentalId,carId,customerId,startDate,dueDate,daysOverdue");
            writer.newLine();
            for (Rental r : rows) {
                long daysOverdue = ChronoUnit.DAYS.between(r.dueDate(), today);
                writer.write(String.join(",", String.valueOf(r.id()), String.valueOf(r.carId()),
                        String.valueOf(r.customerId()), r.startDate().toString(),
                        r.dueDate().toString(), String.valueOf(daysOverdue)));
                writer.newLine();
            }
        }
        return rows.size();
    }
}
