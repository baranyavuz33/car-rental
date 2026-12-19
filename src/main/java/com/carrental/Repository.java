package com.carrental;

import java.util.List;
import java.util.Optional;

/**
 * Generic storage contract.
 *
 * @param <T>  the entity type (Car, Customer, Rental)
 * @param <ID> the type of the entity id
 */
public interface Repository<T, ID> {

    /** Inserts a new item or replaces the item with the same id. */
    T save(T item);

    Optional<T> findById(ID id);

    /** All items, ordered by id. */
    List<T> findAll();

    /** Returns true if an item was removed. */
    boolean deleteById(ID id);

    /** Returns a new unique id (thread-safe). */
    long nextId();
}
