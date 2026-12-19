package com.carrental;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** Parsed "--name value" options of one command, plus a tokenizer that understands quotes. */
public final class Options {

    private final Map<String, String> values;

    private Options(Map<String, String> values) {
        this.values = values;
    }

    /** Splits a line into words. Text inside double quotes is one word. */
    public static List<String> tokenize(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean hasToken = false;
        for (char ch : line.toCharArray()) {
            if (ch == '"') {
                inQuotes = !inQuotes;
                hasToken = true;
            } else if (Character.isWhitespace(ch) && !inQuotes) {
                if (hasToken) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    hasToken = false;
                }
            } else {
                current.append(ch);
                hasToken = true;
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("Missing closing quote (\").");
        }
        if (hasToken) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    /** Reads "--name value" pairs starting at index "from". Only the allowed names are accepted. */
    public static Options parse(List<String> tokens, int from, Set<String> allowed) {
        Map<String, String> values = new HashMap<>();
        for (int i = from; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (!token.startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument '" + token + "'. Options look like --name value.");
            }
            String name = token.substring(2);
            if (!allowed.contains(name)) {
                throw new IllegalArgumentException("Unknown option --" + name + ". Allowed: "
                        + (allowed.isEmpty() ? "(none)" : "--" + String.join(", --", new java.util.TreeSet<>(allowed))));
            }
            if (i + 1 >= tokens.size() || tokens.get(i + 1).startsWith("--")) {
                throw new IllegalArgumentException("Option --" + name + " needs a value.");
            }
            values.put(name, tokens.get(++i));
        }
        return new Options(values);
    }

    public Optional<String> text(String name) {
        return Optional.ofNullable(values.get(name));
    }

    public String requiredText(String name) {
        return text(name).orElseThrow(() -> new IllegalArgumentException("Missing required option --" + name + "."));
    }

    public Optional<Long> optLong(String name) {
        return text(name).map(v -> convert(name, v, Long::parseLong, "a whole number"));
    }

    public long requiredLong(String name) {
        return optLong(name).orElseThrow(() -> new IllegalArgumentException("Missing required option --" + name + "."));
    }

    public Optional<Integer> optInt(String name) {
        return text(name).map(v -> convert(name, v, Integer::parseInt, "a whole number"));
    }

    public int requiredInt(String name) {
        return optInt(name).orElseThrow(() -> new IllegalArgumentException("Missing required option --" + name + "."));
    }

    public Optional<Double> optDouble(String name) {
        return text(name).map(v -> convert(name, v, Double::parseDouble, "a number"));
    }

    public double requiredDouble(String name) {
        return optDouble(name).orElseThrow(() -> new IllegalArgumentException("Missing required option --" + name + "."));
    }

    public Optional<Boolean> optBoolean(String name) {
        return text(name).map(v -> convert(name, v, Options::parseBoolean, "true or false"));
    }

    public <R> Optional<R> opt(String name, Function<String, R> parser, String kind) {
        return text(name).map(v -> convert(name, v, parser, kind));
    }

    private static boolean parseBoolean(String value) {
        if (value.equalsIgnoreCase("true")) {
            return true;
        }
        if (value.equalsIgnoreCase("false")) {
            return false;
        }
        throw new IllegalArgumentException(value);
    }

    private static <R> R convert(String name, String value, Function<String, R> parser, String kind) {
        try {
            return parser.apply(value);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Option --" + name + " must be " + kind + ", got '" + value + "'.");
        }
    }
}
