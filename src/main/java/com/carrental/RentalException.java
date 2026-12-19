package com.carrental;

/** Thrown when a business rule is broken (for example: car is not available). */
public class RentalException extends RuntimeException {

    public RentalException(String message) {
        super(message);
    }
}
