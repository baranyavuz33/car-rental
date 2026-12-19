package com.carrental;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

/** Reads @NotBlank and @Range from record components (reflection) and checks the values. */
public final class Validator {

    private Validator() {
    }

    /** Returns a list of error messages. The list is empty when the record is valid. */
    public static List<String> validate(Record record) {
        List<String> errors = new ArrayList<>();
        for (RecordComponent component : record.getClass().getRecordComponents()) {
            Object value = readValue(record, component);
            String name = component.getName();

            if (component.isAnnotationPresent(NotBlank.class)
                    && (value == null || value.toString().isBlank())) {
                errors.add(name + " must not be blank");
            }

            Range range = component.getAnnotation(Range.class);
            if (range != null && value instanceof Number number) {
                double d = number.doubleValue();
                if (d < range.min() || d > range.max()) {
                    errors.add(name + " must be between " + range.min() + " and " + range.max()
                            + " (got " + d + ")");
                }
            }
        }
        return errors;
    }

    /** Throws IllegalArgumentException if the record is not valid. */
    public static void check(Record record) {
        List<String> errors = validate(record);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", errors));
        }
    }

    private static Object readValue(Record record, RecordComponent component) {
        try {
            return component.getAccessor().invoke(record);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Cannot read " + component.getName(), e);
        }
    }
}
