package com.carrental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ValidatorTest {

    @Test
    void validCarHasNoErrors() {
        Car car = new Car(1, "AAA", "Toyota", "Corolla", 2020, 40, true);
        assertTrue(Validator.validate(car).isEmpty());
    }

    @Test
    void blankBrandIsRejectedByNotBlank() {
        Car car = new Car(1, "AAA", "   ", "Corolla", 2020, 40, true);
        List<String> errors = Validator.validate(car);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("brand"));
    }

    @Test
    void outOfRangeYearAndRateAreRejectedByRange() {
        Car car = new Car(1, "AAA", "Toyota", "Corolla", 1800, 0, true);
        List<String> errors = Validator.validate(car);
        assertEquals(2, errors.size());
        assertThrows(IllegalArgumentException.class, () -> Validator.check(car));
    }

    @Test
    void validateWorksForOtherRecordsToo() {
        assertFalse(Validator.validate(new Customer(1, "", "a@x.com", "Izmir")).isEmpty());
        assertTrue(Validator.validate(new Customer(1, "Alice", "a@x.com", "Izmir")).isEmpty());
    }

    @Test
    void serviceRejectsInvalidInputWithClearMessage(@TempDir Path dir) throws Exception {
        RentalService service = TestSupport.service(dir);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.addCar("AAA", "Toyota", "Corolla", 2020, -5));
        assertTrue(e.getMessage().contains("dailyRate"));
        assertThrows(IllegalArgumentException.class, () -> service.addCustomer("Alice", "not-an-email", "Izmir"));
    }
}
