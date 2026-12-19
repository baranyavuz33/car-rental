package com.carrental;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/** Small helper that builds a service with JSON repositories in a temp folder. */
final class TestSupport {

    /** Fixed "today" for all tests: 2027-01-01. */
    static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-01T10:00:00Z"), ZoneOffset.UTC);

    private TestSupport() {
    }

    static JsonRepository<Car, Long> cars(Path dir) throws IOException {
        return new JsonRepository<>(dir.resolve("cars.json"), Car.class, Car::id);
    }

    static JsonRepository<Customer, Long> customers(Path dir) throws IOException {
        return new JsonRepository<>(dir.resolve("customers.json"), Customer.class, Customer::id);
    }

    static JsonRepository<Rental, Long> rentals(Path dir) throws IOException {
        return new JsonRepository<>(dir.resolve("rentals.json"), Rental.class, Rental::id);
    }

    static RentalService service(Path dir) throws IOException {
        return new RentalService(cars(dir), customers(dir), rentals(dir), 50.0, CLOCK);
    }
}
