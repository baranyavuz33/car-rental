package com.carrental;

import java.time.LocalDate;

/** One rental of a car by a customer. returnDate is null while the car is still rented. */
public record Rental(
        long id,
        long carId,
        long customerId,
        LocalDate startDate,
        LocalDate dueDate,
        LocalDate returnDate,
        @Range(min = 0, max = 1_000_000_000) double totalFee,
        @Range(min = 0, max = 1_000_000_000) double lateFee) {

    /** True while the car has not been returned yet. */
    public boolean active() {
        return returnDate == null;
    }

    /** True if the rental is still active and the due date is before the given day. */
    public boolean overdueOn(LocalDate today) {
        return active() && dueDate.isBefore(today);
    }
}
