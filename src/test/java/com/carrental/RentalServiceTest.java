package com.carrental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RentalServiceTest {

    @TempDir
    Path dir;

    RentalService service;

    @BeforeEach
    void setUp() throws IOException {
        service = TestSupport.service(dir);
    }

    // ---------------------------------------------------------- CRUD

    @Test
    void addAndFindCar() {
        Car car = service.addCar("34 abc 123", "Toyota", "Corolla", 2020, 40);
        assertEquals(1, car.id());
        assertEquals("34 ABC 123", car.plateNumber()); // normalized to upper case
        assertTrue(car.available());
        assertEquals(car, service.findCar(1).orElseThrow());
        assertTrue(service.findCar(99).isEmpty());
    }

    @Test
    void updateCarChangesFieldsButKeepsId() {
        Car car = service.addCar("AAA", "Toyota", "Corolla", 2020, 40);
        service.updateCar(new Car(car.id(), "BBB", "Honda", "Civic", 2021, 55, true));
        Car updated = service.findCar(car.id()).orElseThrow();
        assertEquals("Honda", updated.brand());
        assertEquals("BBB", updated.plateNumber());
        assertEquals(55, updated.dailyRate());
    }

    @Test
    void deleteCarRemovesItAndFreesPlate() {
        Car car = service.addCar("AAA", "Toyota", "Corolla", 2020, 40);
        service.deleteCar(car.id());
        assertTrue(service.listCars().isEmpty());
        service.addCar("AAA", "Toyota", "Corolla", 2020, 40); // plate can be used again
    }

    @Test
    void customerCrud() {
        Customer c = service.addCustomer("Alice Smith", "Alice@Example.com", "Istanbul");
        assertEquals("alice@example.com", c.email());
        service.updateCustomer(new Customer(c.id(), "Alice Brown", c.email(), "Ankara"));
        assertEquals("Ankara", service.findCustomer(c.id()).orElseThrow().city());
        service.deleteCustomer(c.id());
        assertTrue(service.findCustomer(c.id()).isEmpty());
    }

    // ------------------------------------------------- unique values

    @Test
    void duplicatePlateIsRejected() {
        service.addCar("AAA", "Toyota", "Corolla", 2020, 40);
        RentalException e = assertThrows(RentalException.class,
                () -> service.addCar("aaa", "Honda", "Civic", 2021, 50));
        assertTrue(e.getMessage().contains("already registered"));
    }

    @Test
    void duplicateEmailIsRejected() {
        service.addCustomer("Alice", "a@x.com", "Izmir");
        assertThrows(RentalException.class, () -> service.addCustomer("Bob", "A@X.com", "Izmir"));
    }

    // ----------------------------------------------- search & filter

    @Test
    void searchCarsByBrandAvailabilityAndMaxRate() {
        Car a = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        service.addCar("B1", "Toyota", "Yaris", 2019, 30);
        service.addCar("C1", "Honda", "Civic", 2021, 60);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        service.rent(a.id(), customer.id(), 1);

        assertEquals(2, service.searchCars("toyota", null, null).size());
        assertEquals(1, service.searchCars("Toyota", true, null).size());
        assertEquals(2, service.searchCars(null, true, 60.0).size());
        assertEquals(1, service.searchCars("Toyota", true, 35.0).size());
    }

    @Test
    void searchCustomersByNameAndCity() {
        service.addCustomer("Alice Smith", "a@x.com", "Istanbul");
        service.addCustomer("Alice Jones", "b@x.com", "Ankara");
        service.addCustomer("Bob Smith", "c@x.com", "Istanbul");
        assertEquals(2, service.searchCustomers("alice", null).size());
        assertEquals(2, service.searchCustomers(null, "istanbul").size());
        assertEquals(1, service.searchCustomers("alice", "Istanbul").size());
        assertTrue(service.searchCustomers("zoe", null).isEmpty());
    }

    // ------------------------------------------------ business rules

    @Test
    void rentMakesCarUnavailableAndSetsDueDate() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        Rental rental = service.rent(car.id(), customer.id(), 3);
        assertEquals(LocalDate.of(2027, 1, 4), rental.dueDate());
        assertEquals(120.0, rental.totalFee());
        assertTrue(rental.active());
        assertFalse(service.findCar(car.id()).orElseThrow().available());
    }

    @Test
    void rentingAnUnavailableCarFails() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        service.rent(car.id(), customer.id(), 2);
        RentalException e = assertThrows(RentalException.class,
                () -> service.rent(car.id(), customer.id(), 2));
        assertTrue(e.getMessage().contains("not available"));
    }

    @Test
    void rentingForLessThanOneDayFails() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        assertThrows(RentalException.class, () -> service.rent(car.id(), customer.id(), 0));
        assertThrows(RentalException.class, () -> service.rent(car.id(), customer.id(), -3));
        assertTrue(service.findCar(car.id()).orElseThrow().available());
    }

    @Test
    void rentingWithUnknownCarOrCustomerFails() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        assertThrows(RentalException.class, () -> service.rent(car.id(), 99, 1));
        assertThrows(RentalException.class, () -> service.rent(99, 1, 1));
    }

    @Test
    void returnOnTimeHasNoLateFeeAndFreesTheCar() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        Rental rental = service.rent(car.id(), customer.id(), 3);
        Rental closed = service.returnCar(rental.id(), LocalDate.of(2027, 1, 4)); // exactly on due date
        assertEquals(0.0, closed.lateFee());
        assertFalse(closed.active());
        assertTrue(service.findCar(car.id()).orElseThrow().available());
    }

    @Test
    void lateReturnCalculatesLateFee() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        Rental rental = service.rent(car.id(), customer.id(), 3); // due 2027-01-04
        Rental closed = service.returnCar(rental.id(), LocalDate.of(2027, 1, 7)); // 3 days late
        assertEquals(150.0, closed.lateFee()); // 3 x 50.0
    }

    @Test
    void returningTwiceFails() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        Rental rental = service.rent(car.id(), customer.id(), 1);
        service.returnCar(rental.id(), LocalDate.of(2027, 1, 2));
        assertThrows(RentalException.class, () -> service.returnCar(rental.id(), LocalDate.of(2027, 1, 2)));
    }

    @Test
    void carAndCustomerWithActiveRentalCannotBeDeleted() {
        Car car = service.addCar("A1", "Toyota", "Corolla", 2020, 40);
        Customer customer = service.addCustomer("Alice", "a@x.com", "Izmir");
        Rental rental = service.rent(car.id(), customer.id(), 2);

        assertThrows(RentalException.class, () -> service.deleteCar(car.id()));
        assertThrows(RentalException.class, () -> service.deleteCustomer(customer.id()));

        service.returnCar(rental.id(), LocalDate.of(2027, 1, 2));
        service.deleteCar(car.id()); // allowed after the return
        service.deleteCustomer(customer.id());
        assertEquals(List.of(), service.listCars());
    }
}
