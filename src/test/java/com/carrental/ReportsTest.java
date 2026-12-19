package com.carrental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportsTest {

    private static Rental rental(long id, long carId, LocalDate due, LocalDate returned) {
        return new Rental(id, carId, 1, due.minusDays(3), due, returned, 100, 0);
    }

    @Test
    void overdueShowsOnlyActiveLateRentalsSortedByDueDate() {
        LocalDate today = LocalDate.of(2027, 1, 10);
        List<Rental> rentals = List.of(
                rental(1, 1, LocalDate.of(2027, 1, 5), null),                       // late
                rental(2, 2, LocalDate.of(2027, 1, 2), null),                       // later, but even older due date
                rental(3, 3, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 2)),   // returned
                rental(4, 4, LocalDate.of(2027, 1, 20), null));                     // not due yet
        List<Rental> result = Reports.overdue(rentals, today);
        assertEquals(List.of(2L, 1L), result.stream().map(Rental::id).toList());
    }

    @Test
    void overdueIsEmptyWhenNothingIsLate() {
        assertTrue(Reports.overdue(List.of(rental(1, 1, LocalDate.of(2027, 1, 20), null)),
                LocalDate.of(2027, 1, 10)).isEmpty());
    }

    @Test
    void topCarsAreCountedAndSortedDescending() {
        LocalDate d = LocalDate.of(2027, 1, 5);
        List<Rental> rentals = List.of(rental(1, 5, d, null), rental(2, 7, d, null), rental(3, 7, d, null),
                rental(4, 7, d, null), rental(5, 5, d, null), rental(6, 9, d, null));
        List<Map.Entry<Long, Long>> top = Reports.topCars(rentals);
        assertEquals(List.of(7L, 5L, 9L), top.stream().map(Map.Entry::getKey).toList());
        assertEquals(List.of(3L, 2L, 1L), top.stream().map(Map.Entry::getValue).toList());
    }

    @Test
    void customersByCityAreCountedAndSortedDescending() {
        List<Customer> customers = List.of(
                new Customer(1, "A", "a@x.com", "Izmir"),
                new Customer(2, "B", "b@x.com", "Ankara"),
                new Customer(3, "C", "c@x.com", "Ankara"),
                new Customer(4, "D", "d@x.com", "Ankara"),
                new Customer(5, "E", "e@x.com", "Bursa"));
        List<Map.Entry<String, Long>> result = Reports.customersByCity(customers);
        assertEquals("Ankara", result.get(0).getKey());
        assertEquals(3L, result.get(0).getValue());
        assertEquals(List.of("Ankara", "Bursa", "Izmir"), result.stream().map(Map.Entry::getKey).toList());
    }
}
