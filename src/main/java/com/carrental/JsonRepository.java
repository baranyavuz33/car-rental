package com.carrental;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * Generic repository that keeps items in memory and stores them in one JSON file.
 * The same class is used for Car, Customer and Rental.
 */
public class JsonRepository<T, ID extends Number> implements Repository<T, ID> {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT);

    private final Path file;
    private final Class<T> type;
    private final Function<T, ID> idGetter;

    // Thread-safe map: O(1) lookup by id, safe for the auto-save thread and the CLI thread.
    private final Map<ID, T> items = new ConcurrentHashMap<>();
    // Thread-safe id counter.
    private final AtomicLong lastId = new AtomicLong(0);
    // True when there are changes that are not written to disk yet.
    private final AtomicBoolean dirty = new AtomicBoolean(false);

    /** Creates the data directory if needed and loads the file if it exists. */
    public JsonRepository(Path file, Class<T> type, Function<T, ID> idGetter) throws IOException {
        this.file = file.toAbsolutePath();
        this.type = type;
        this.idGetter = idGetter;
        Files.createDirectories(this.file.getParent());
        load();
    }

    private void load() throws IOException {
        if (!Files.exists(file)) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            List<T> loaded = MAPPER.readValue(reader,
                    MAPPER.getTypeFactory().constructCollectionType(List.class, type));
            for (T item : loaded) {
                items.put(idGetter.apply(item), item);
                // Keep the counter at the biggest loaded id so new ids never collide.
                lastId.accumulateAndGet(idGetter.apply(item).longValue(), Math::max);
            }
        }
    }

    @Override
    public T save(T item) {
        items.put(idGetter.apply(item), item);
        dirty.set(true);
        return item;
    }

    @Override
    public Optional<T> findById(ID id) {
        return Optional.ofNullable(items.get(id));
    }

    @Override
    public List<T> findAll() {
        List<T> result = new ArrayList<>(items.values());
        result.sort(Comparator.comparingLong(item -> idGetter.apply(item).longValue()));
        return result;
    }

    @Override
    public boolean deleteById(ID id) {
        boolean removed = items.remove(id) != null;
        if (removed) {
            dirty.set(true);
        }
        return removed;
    }

    @Override
    public long nextId() {
        return lastId.incrementAndGet();
    }

    public boolean isDirty() {
        return dirty.get();
    }

    public Path getFile() {
        return file;
    }

    /**
     * Writes the data to disk if something changed.
     * Safe save: write a temp file in the same folder, then move it over the real file.
     *
     * @return true if the file was written
     */
    public synchronized boolean flush() throws IOException {
        if (!dirty.compareAndSet(true, false)) {
            return false;
        }
        Path temp = null;
        try {
            List<T> snapshot = findAll();
            temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(temp)) {
                MAPPER.writeValue(writer, snapshot);
            }
            moveIntoPlace(temp);
            return true;
        } catch (IOException | RuntimeException e) {
            dirty.set(true); // nothing was saved, so try again next time
            if (temp != null) {
                Files.deleteIfExists(temp);
            }
            throw e;
        }
    }

    private void moveIntoPlace(Path temp) throws IOException {
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            // Some file systems cannot move atomically. Use a normal move instead.
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
