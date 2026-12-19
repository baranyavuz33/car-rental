# DriveLog CLI

**DriveLog CLI** is a terminal-based Car Rental & Fleet Management System (team **DriveDevs**).
It is the term project for **BIM2005 Computer Programming III (Fall 2026)**.

You manage cars and customers, rent cars out, return them (with an automatic late fee) and look at reports.
All data is stored in JSON files and loaded again when the program starts.

## Features

- Three connected entities, written as Java `record`s: `Car`, `Customer`, `Rental`
- Full CRUD (`add`, `list`, `find`, `update`, `delete`) for cars and customers
- Rental process: `rental rent`, `rental return`, `rental list`, `rental find`
- Search and filter: cars by brand / availability / max daily rate, customers by name / city
- Three stream reports (overdue rentals, top cars, customers by city) and CSV export of the overdue report
- JSON storage with safe saving (temp file + atomic move)
- Background auto-save every 60 seconds and a clean shutdown
- Interactive prompt with quoted arguments, `help`, `history` and `exit`
- Bad input never crashes the program: the error goes to `stderr` and the prompt continues

### Business rules

1. Only cars with `available == true` can be rented.
2. A rental must be at least 1 day long.
3. Returning after the due date adds a late fee: `days late x CAR_RENTAL_LATE_FEE`.
4. A car or a customer with an active rental cannot be deleted.
5. Plate numbers and e-mail addresses must be unique. The car and the customer of a rental must exist.

## Requirements

- **Java 25** (JDK)
- Nothing else. Maven is downloaded by the Maven Wrapper.

## Build, test, run

```bash
./mvnw clean package          # builds target/car-rental.jar (runs the tests too)
./mvnw test                   # runs only the tests
java -jar target/car-rental.jar [--data-dir <path>]
```

On Windows use `mvnw.cmd` instead of `./mvnw`.

Startup options:

| Option | Meaning |
|---|---|
| `--data-dir <path>` | Folder for `cars.json`, `customers.json`, `rentals.json` (default `./data`, created if missing) |
| `--help` | Show usage, exit code 0 |
| `--version` | Show version, exit code 0 |

Exit codes: `0` normal exit / `--help` / `--version`, `2` wrong startup arguments or invalid environment value, `1` data files cannot be read.
Normal output goes to `stdout`, all error messages go to `stderr`.

### Environment variable

| Variable | Default | Meaning |
|---|---|---|
| `CAR_RENTAL_LATE_FEE` | `50.0` | Late fee **per day** after the due date. Must be a number >= 0, otherwise the program exits with code 2. |

```bash
CAR_RENTAL_LATE_FEE=75 java -jar target/car-rental.jar          # Linux / macOS
$env:CAR_RENTAL_LATE_FEE = "75"; java -jar target/car-rental.jar  # PowerShell
```

## Command reference

Values with spaces need quotes: `--name "Alice Smith"`.

| Command | Description |
|---|---|
| `car add --plate P --brand B --model M --year Y --rate R` | Add a car (plate is stored in upper case) |
| `car list` | List all cars |
| `car find --id N` | Show one car |
| `car update --id N [--plate] [--brand] [--model] [--year] [--rate]` | Change fields of a car |
| `car delete --id N` | Delete a car (not allowed while rented) |
| `car search [--brand B] [--available true\|false] [--max-rate R]` | Filter cars (all filters optional, combined with AND) |
| `customer add --name N --email E --city C` | Add a customer (email is stored in lower case) |
| `customer list` / `customer find --id N` | List / show customers |
| `customer update --id N [--name] [--email] [--city]` | Change fields of a customer |
| `customer delete --id N` | Delete a customer (not allowed while renting) |
| `customer search [--name N] [--city C]` | Name = contains, city = exact (ignore case) |
| `rental rent --car N --customer N --days D` | Rent a car. Due date = today + D days |
| `rental return --id N [--date YYYY-MM-DD]` | Return a car. Default date is today |
| `rental list` / `rental find --id N` | List / show rentals |
| `report overdue` | Active rentals past their due date, oldest first |
| `report top-cars` | Cars ordered by number of rentals |
| `report customers-by-city` | Number of customers per city |
| `report export overdue --file FILE.csv` | Write the overdue report to a CSV file |
| `help`, `history`, `exit` | Help, last 20 commands of this session, save and quit |

## Example session

```
$ java -jar target/car-rental.jar --data-dir ./data
DriveLog CLI 1.0.0. Data folder: /home/user/project/data
Type 'help' for commands, 'exit' to quit.
car-rental> car add --plate "34 ABC 123" --brand Toyota --model Corolla --year 2020 --rate 40
Car 1 added.
car-rental> customer add --name "Alice Smith" --email alice@example.com --city Istanbul
Customer 1 added.
car-rental> rental rent --car 1 --customer 1 --days 3
Rental 1 created. Due date: 2027-01-04. Total fee: 120.00
car-rental> rental rent --car 1 --customer 1 --days 3
Error: Car 1 is not available.
car-rental> car delete --id 1
Error: Car 1 has an active rental and cannot be deleted.
car-rental> rental return --id 1 --date 2027-01-06
Rental 1 returned on 2027-01-06. Late fee: 100.00
car-rental> car search --brand toyota --available true
Car 1 | 34 ABC 123 | Toyota Corolla | 2020 | 40.00/day | available
car-rental> report top-cars
1. Toyota Corolla (34 ABC 123) - 1 rental(s)
car-rental> report overdue
No overdue rentals.
car-rental> exit
```

(The `Error:` lines are printed to `stderr`.)

## Data structure choices (Week 4)

| Structure | Where | Why |
|---|---|---|
| `ConcurrentHashMap<ID, T>` | `JsonRepository` | O(1) lookup by id. It is thread-safe, which we need because the auto-save thread reads the map while the user thread changes it. |
| `Set<String>` (`ConcurrentHashMap.newKeySet()`) | `RentalService` (`plates`, `emails`) | A set cannot hold duplicates and `add()` returns `false` if the value exists, so unique plate numbers and e-mails are checked in O(1). |
| `List<T>` (`ArrayList`) | `findAll()`, search results, reports | Query results have an order (by id, by due date, by count), and a list keeps that order. |
| `Deque<String>` (`ArrayDeque`) | `Cli` (`history`) | New commands are added at the end and the oldest is removed from the front when there are more than 20. A deque does both in O(1). |

`Car`, `Customer` and `Rental` are `record`s, so `equals` and `hashCode` are generated correctly from all fields.

## How the course topics are covered

| Week | Topic | Where |
|---|---|---|
| 1 | Command line | `Main` (options, env variable, exit codes, stdout/stderr) |
| 2 | Git | local repository with several commits |
| 3 | Maven | `pom.xml` (Java 25, shade plugin), Maven Wrapper |
| 4 | Data structures | see table above |
| 5 | Files | `JsonRepository` (Jackson, `java.nio.file`, try-with-resources, temp file + `ATOMIC_MOVE`), `Reports.exportOverdueCsv` |
| 6 | Generics | `Repository<T, ID>` and `JsonRepository<T, ID>` used by all three entities |
| 7 | Annotations | `@NotBlank`, `@Range` (runtime, read by `Validator` with reflection), `@Override` |
| 8 | Functional programming | lambdas, method references, `Comparator.comparing`, `Optional` (`findById`, `Options`) |
| 9 | Testing | `src/test/java` (JUnit 5, `@TempDir`) |
| 10 | Streams | `Reports` (`groupingBy`, `counting`, `sorted`), search filters |
| 11 | Concurrency | `AutoSaver` (`ScheduledExecutorService` every 60 s, `shutdown` + `awaitTermination`, shutdown hook) |
| 12 | Atomic variables | `AtomicLong` ids (set to the biggest loaded id), `AtomicBoolean` dirty flag, `ConcurrentHashMap` |

### Safe save in short

1. `flush()` only runs if the `dirty` flag (`AtomicBoolean`) is true.
2. It writes the JSON into a temp file in the same folder.
3. It moves the temp file over the real file with `ATOMIC_MOVE` (plain move only if the file system does not support it).
   So a crash during saving never leaves a half-written data file.

## Project structure

```
src/main/java/com/carrental/
  Main.java           startup arguments, environment, loading, shutdown
  Cli.java            prompt loop and commands
  Options.java        quote-aware tokenizer and --option parser
  Car.java, Customer.java, Rental.java    records
  NotBlank.java, Range.java, Validator.java    validation annotations + reflection checker
  Repository.java, JsonRepository.java    generic storage
  RentalService.java  business rules, CRUD, search
  Reports.java        stream reports + CSV export
  AutoSaver.java      background auto-save
  RentalException.java
src/test/java/com/carrental/   JUnit 5 tests
```

## Team members and who did what

The work was shared equally between the three team members. Every member also reviewed the code and the tests of the others and can explain the whole project.

| Member | Main responsibility | Share |
|---|---|---|
| **Baran Yavuz** | Command line and project setup: `Main` (options, environment variable, exit codes), `Cli`, `Options`, Maven and Maven Wrapper, Git repository, tests for the command line | 1/3 |
| **Esra Menteş** | Domain and business rules: `Car`, `Customer`, `Rental`, `@NotBlank`, `@Range`, `Validator`, `RentalService` (CRUD, search, rental rules, late fee), tests for rules and validation | 1/3 |
| **Losine a Kenneh** | Data and reports: `Repository`, `JsonRepository`, `AutoSaver` (JSON files, safe save, auto-save), stream reports, CSV export, tests for persistence and reports | 1/3 |

Shared by all three: README, example session, manual testing, final demo.