package com.carrental;

/** A customer who rents cars. */
public record Customer(
        long id,
        @NotBlank String name,
        @NotBlank String email,
        @NotBlank String city) {

    public Customer withId(long newId) {
        return new Customer(newId, name, email, city);
    }
}
