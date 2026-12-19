package com.carrental;

/** A car that can be rented. */
public record Car(
        long id,
        @NotBlank String plateNumber,
        @NotBlank String brand,
        @NotBlank String model,
        @Range(min = 1950, max = 2100) int year,
        @Range(min = 0.01, max = 100000) double dailyRate,
        boolean available) {

    /** Records are immutable, so "changing" the id means creating a copy. */
    public Car withId(long newId) {
        return new Car(newId, plateNumber, brand, model, year, dailyRate, available);
    }
}
