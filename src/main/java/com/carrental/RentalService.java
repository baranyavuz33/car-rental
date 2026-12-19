package com.carrental;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** All business rules live here. The CLI only calls these methods. */
public class RentalService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final Repository<Car, Long> cars;
    private final Repository<Customer, Long> customers;
    private final Repository<Rental, Long> rentals;
    private final double lateFeePerDay;
    private final Clock clock;

    // Sets give fast "is this value already used?" checks.
    private final Set<String> plates = ConcurrentHashMap.newKeySet();
    private final Set<String> emails = ConcurrentHashMap.newKeySet();

    public RentalService(Repository<Car, Long> cars, Repository<Customer, Long> customers,
                         Repository<Rental, Long> rentals, double lateFeePerDay, Clock clock) {
        this.cars = cars;
        this.customers = customers;
        this.rentals = rentals;
        this.lateFeePerDay = lateFeePerDay;
        this.clock = clock;
        // Fill the unique-value sets from the data loaded from disk.
        cars.findAll().forEach(c -> plates.add(c.plateNumber()));
        customers.findAll().forEach(c -> emails.add(c.email()));
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public double lateFeePerDay() {
        return lateFeePerDay;
    }

    // ---------------------------------------------------------------- cars

    public synchronized Car addCar(String plate, String brand, String model, int year, double dailyRate) {
        String normalized = normalizePlate(plate);
        Car draft = new Car(0, normalized, brand.trim(), model.trim(), year, dailyRate, true);
        Validator.check(draft);
        if (!plates.add(normalized)) {
            throw new RentalException("Plate number " + normalized + " is already registered.");
        }
        return cars.save(draft.withId(cars.nextId()));
    }

    public Optional<Car> findCar(long id) {
        return cars.findById(id);
    }

    public List<Car> listCars() {
        return cars.findAll();
    }

    /** Replaces the car with the same id. The "available" flag is kept (only rentals change it). */
    public synchronized Car updateCar(Car changed) {
        Car old = cars.findById(changed.id())
                .orElseThrow(() -> new RentalException("Car " + changed.id() + " not found."));
        String normalized = normalizePlate(changed.plateNumber());
        Car updated = new Car(old.id(), normalized, changed.brand().trim(), changed.model().trim(),
                changed.year(), changed.dailyRate(), old.available());
        Validator.check(updated);
        if (!normalized.equals(old.plateNumber())) {
            if (!plates.add(normalized)) {
                throw new RentalException("Plate number " + normalized + " is already registered.");
            }
            plates.remove(old.plateNumber());
        }
        return cars.save(updated);
    }

    public synchronized void deleteCar(long id) {
        Car car = cars.findById(id).orElseThrow(() -> new RentalException("Car " + id + " not found."));
        boolean hasActiveRental = rentals.findAll().stream()
                .anyMatch(r -> r.active() && r.carId() == id);
        if (hasActiveRental) {
            throw new RentalException("Car " + id + " has an active rental and cannot be deleted.");
        }
        cars.deleteById(id);
        plates.remove(car.plateNumber());
    }

    /** Any argument may be null, which means "do not filter by this field". */
    public List<Car> searchCars(String brand, Boolean available, Double maxRate) {
        return cars.findAll().stream()
                .filter(c -> brand == null || c.brand().equalsIgnoreCase(brand.trim()))
                .filter(c -> available == null || c.available() == available)
                .filter(c -> maxRate == null || c.dailyRate() <= maxRate)
                .toList();
    }

    // ----------------------------------------------------------- customers

    public synchronized Customer addCustomer(String name, String email, String city) {
        String normalized = normalizeEmail(email);
        Customer draft = new Customer(0, name.trim(), normalized, city.trim());
        Validator.check(draft);
        checkEmailFormat(normalized);
        if (!emails.add(normalized)) {
            throw new RentalException("Email " + normalized + " is already registered.");
        }
        return customers.save(draft.withId(customers.nextId()));
    }

    public Optional<Customer> findCustomer(long id) {
        return customers.findById(id);
    }

    public List<Customer> listCustomers() {
        return customers.findAll();
    }

    public synchronized Customer updateCustomer(Customer changed) {
        Customer old = customers.findById(changed.id())
                .orElseThrow(() -> new RentalException("Customer " + changed.id() + " not found."));
        String normalized = normalizeEmail(changed.email());
        Customer updated = new Customer(old.id(), changed.name().trim(), normalized, changed.city().trim());
        Validator.check(updated);
        checkEmailFormat(normalized);
        if (!normalized.equals(old.email())) {
            if (!emails.add(normalized)) {
                throw new RentalException("Email " + normalized + " is already registered.");
            }
            emails.remove(old.email());
        }
        return customers.save(updated);
    }

    public synchronized void deleteCustomer(long id) {
        Customer customer = customers.findById(id)
                .orElseThrow(() -> new RentalException("Customer " + id + " not found."));
        boolean hasActiveRental = rentals.findAll().stream()
                .anyMatch(r -> r.active() && r.customerId() == id);
        if (hasActiveRental) {
            throw new RentalException("Customer " + id + " has an active rental and cannot be deleted.");
        }
        customers.deleteById(id);
        emails.remove(customer.email());
    }

    /** Any argument may be null, which means "do not filter by this field". */
    public List<Customer> searchCustomers(String name, String city) {
        return customers.findAll().stream()
                .filter(c -> name == null || c.name().toLowerCase(Locale.ROOT)
                        .contains(name.trim().toLowerCase(Locale.ROOT)))
                .filter(c -> city == null || c.city().equalsIgnoreCase(city.trim()))
                .toList();
    }

    // ------------------------------------------------------------- rentals

    /** Rules: car must exist and be available, customer must exist, days must be at least 1. */
    public synchronized Rental rent(long carId, long customerId, int days) {
        if (days < 1) {
            throw new RentalException("Rental duration must be at least 1 day (got " + days + ").");
        }
        Car car = cars.findById(carId).orElseThrow(() -> new RentalException("Car " + carId + " not found."));
        customers.findById(customerId)
                .orElseThrow(() -> new RentalException("Customer " + customerId + " not found."));
        if (!car.available()) {
            throw new RentalException("Car " + carId + " is not available.");
        }

        LocalDate start = today();
        double totalFee = round2(days * car.dailyRate());
        Rental rental = new Rental(rentals.nextId(), carId, customerId, start, start.plusDays(days),
                null, totalFee, 0);
        Validator.check(rental);

        cars.save(new Car(car.id(), car.plateNumber(), car.brand(), car.model(), car.year(),
                car.dailyRate(), false));
        return rentals.save(rental);
    }

    /** Closes a rental. If returnDate is after dueDate, a late fee is added automatically. */
    public synchronized Rental returnCar(long rentalId, LocalDate returnDate) {
        Rental rental = rentals.findById(rentalId)
                .orElseThrow(() -> new RentalException("Rental " + rentalId + " not found."));
        if (!rental.active()) {
            throw new RentalException("Rental " + rentalId + " was already returned on "
                    + rental.returnDate() + ".");
        }
        if (returnDate.isBefore(rental.startDate())) {
            throw new RentalException("Return date cannot be before the start date " + rental.startDate() + ".");
        }

        long lateDays = Math.max(0, ChronoUnit.DAYS.between(rental.dueDate(), returnDate));
        double lateFee = round2(lateDays * lateFeePerDay);
        Rental closed = new Rental(rental.id(), rental.carId(), rental.customerId(), rental.startDate(),
                rental.dueDate(), returnDate, rental.totalFee(), lateFee);

        cars.findById(rental.carId()).ifPresent(car -> cars.save(new Car(car.id(), car.plateNumber(),
                car.brand(), car.model(), car.year(), car.dailyRate(), true)));
        return rentals.save(closed);
    }

    public Optional<Rental> findRental(long id) {
        return rentals.findById(id);
    }

    public List<Rental> listRentals() {
        return rentals.findAll();
    }

    // ------------------------------------------------------------- helpers

    private static String normalizePlate(String plate) {
        return plate.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void checkEmailFormat(String email) {
        if (!EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("email is not a valid address: " + email);
        }
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
