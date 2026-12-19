package com.carrental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PersistenceTest {

    @TempDir
    Path dir;

    @Test
    void dataSurvivesSaveAndReload() throws IOException {
        JsonRepository<Car, Long> repo = TestSupport.cars(dir);
        repo.save(new Car(repo.nextId(), "AAA", "Toyota", "Corolla", 2020, 40, true));
        assertTrue(repo.isDirty());
        assertTrue(repo.flush());
        assertFalse(repo.isDirty());

        JsonRepository<Car, Long> reloaded = TestSupport.cars(dir);
        assertEquals(1, reloaded.findAll().size());
        assertEquals("Toyota", reloaded.findById(1L).orElseThrow().brand());
    }

    @Test
    void rentalWithDatesAndNullReturnDateSurvivesReload() throws IOException {
        JsonRepository<Rental, Long> repo = TestSupport.rentals(dir);
        Rental rental = new Rental(1, 2, 3, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 4), null, 120, 0);
        repo.save(rental);
        repo.flush();
        assertEquals(rental, TestSupport.rentals(dir).findById(1L).orElseThrow());
    }

    @Test
    void idCounterContinuesAfterMaxLoadedId() throws IOException {
        JsonRepository<Car, Long> repo = TestSupport.cars(dir);
        repo.save(new Car(7, "AAA", "Toyota", "Corolla", 2020, 40, true));
        repo.flush();
        assertEquals(8, TestSupport.cars(dir).nextId());
    }

    @Test
    void flushDoesNothingWhenNotDirtyAndLeavesNoTempFiles() throws IOException {
        JsonRepository<Car, Long> repo = TestSupport.cars(dir);
        assertFalse(repo.flush());
        repo.save(new Car(1, "AAA", "Toyota", "Corolla", 2020, 40, true));
        repo.flush();
        try (var files = Files.list(dir)) {
            assertEquals(List.of("cars.json"), files.map(p -> p.getFileName().toString()).toList());
        }
    }

    @Test
    void dataIsLoadedAgainByTheService() throws IOException {
        JsonRepository<Car, Long> cars = TestSupport.cars(dir);
        RentalService service = new RentalService(cars, TestSupport.customers(dir), TestSupport.rentals(dir),
                50.0, TestSupport.CLOCK);
        service.addCar("BBB", "Honda", "Civic", 2021, 50);
        assertTrue(TestSupport.cars(dir).findAll().isEmpty()); // not saved yet: nothing on disk
        cars.flush();

        // a new service reads the saved file
        RentalService again = TestSupport.service(dir);
        assertEquals(1, again.listCars().size());
        // the unique plate set is rebuilt from the loaded data
        assertThrows(RentalException.class, () -> again.addCar("BBB", "Honda", "Civic", 2021, 50));
    }

    @Test
    void autoSaverWritesDirtyDataOnStop() throws IOException {
        JsonRepository<Car, Long> repo = TestSupport.cars(dir);
        AutoSaver saver = new AutoSaver(List.of(repo), new PrintStream(new ByteArrayOutputStream()));
        saver.start(60);
        repo.save(new Car(1, "AAA", "Toyota", "Corolla", 2020, 40, true));
        saver.stop();
        assertTrue(saver.isStopped());
        assertEquals(1, TestSupport.cars(dir).findAll().size());
        saver.stop(); // calling stop twice is safe
    }

    @Test
    void corruptJsonFileGivesAnIOException() throws IOException {
        Files.writeString(dir.resolve("cars.json"), "this is not json");
        assertThrows(IOException.class, () -> TestSupport.cars(dir));
    }

    @Test
    void overdueReportCanBeExportedAsCsv() throws IOException {
        Rental late = new Rental(1, 1, 1, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 25), null, 100, 0);
        Rental ok = new Rental(2, 2, 1, LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 5), null, 100, 0);
        Path csv = dir.resolve("out").resolve("overdue.csv");
        int rows = Reports.exportOverdueCsv(List.of(late, ok), LocalDate.of(2027, 1, 1), csv);
        assertEquals(1, rows);
        assertEquals(List.of("rentalId,carId,customerId,startDate,dueDate,daysOverdue",
                "1,1,1,2026-12-20,2026-12-25,7"), Files.readAllLines(csv));
    }
}
