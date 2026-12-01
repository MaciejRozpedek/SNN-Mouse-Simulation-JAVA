package com.macroz.snnmousesimulation.config;

import com.macroz.snnmousesimulation.exception.ConfigError;
import com.macroz.snnmousesimulation.exception.SnnParseException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads typed values from config params (e.g. of an input or output)
 * and reports parameters that were never read.
 * For each type T: {@code getT(name, default)}, {@code getOptionalT(name)}, {@code getRequiredT(name)},
 * returning a {@link Param} for chained checks, e.g. {@code getDouble("fov", 120.0).positive().get()}.
 */
public final class ConfigParams {

    private static final Pattern INTEGER = Pattern.compile("[-+]?\\d+");
    private static final Pattern DECIMAL = Pattern.compile("[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?");

    private final Map<String, ConfigValue> values;
    private final int line;
    private final int column;
    private final Set<String> readNames = new LinkedHashSet<>();
    private final List<ConfigError> errors = new ArrayList<>();
    private boolean collecting;

    public ConfigParams(Map<String, ConfigValue> values) {
        this(values, 0, 0);
    }

    // Line and column (1-based) of the params map, used to report missing parameters
    public ConfigParams(Map<String, ConfigValue> values, int line, int column) {
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        this.line = line;
        this.column = column;
    }

    public static ConfigParams of(Map<String, ?> values) {
        Map<String, ConfigValue> converted = new LinkedHashMap<>();
        values.forEach((name, value) -> converted.put(name, ConfigValue.of(value)));
        return new ConfigParams(converted);
    }

    /**
     * Creates an object from these params. Invalid parameter values are reported at their
     * position and unread parameters are reported as unknown.
     */
    public <T> T build(Function<ConfigParams, T> factory) {
        collecting = true;
        try {
            T result;
            try {
                result = factory.apply(this);
            } catch (RuntimeException e) {
                if (!errors.isEmpty()) {
                    throw new SnnParseException(errors);
                }
                throw e;
            }
            requireNoUnknownKeys();
            if (!errors.isEmpty()) {
                throw new SnnParseException(errors);
            }
            return result;
        } finally {
            collecting = false;
        }
    }

    public NumberParam<Double> getDouble(String name, double defaultValue) {
        return number(name, parseDouble(name), defaultValue, 0.0);
    }

    public NumberParam<Double> getOptionalDouble(String name) {
        return number(name, parseDouble(name), null, 0.0);
    }

    public NumberParam<Double> getRequiredDouble(String name) {
        Optional<Double> parsed = parseDouble(name);
        return number(name, parsed, parsed.isPresent() ? null : missing(name, 0.0), 0.0);
    }

    public NumberParam<Long> getLong(String name, long defaultValue) {
        return number(name, parseLong(name), defaultValue, 0L);
    }

    public NumberParam<Long> getOptionalLong(String name) {
        return number(name, parseLong(name), null, 0L);
    }

    public NumberParam<Long> getRequiredLong(String name) {
        Optional<Long> parsed = parseLong(name);
        return number(name, parsed, parsed.isPresent() ? null : missing(name, 0L), 0L);
    }

    public NumberParam<Integer> getInt(String name, int defaultValue) {
        return number(name, parseInt(name), defaultValue, 0);
    }

    public NumberParam<Integer> getOptionalInt(String name) {
        return number(name, parseInt(name), null, 0);
    }

    public NumberParam<Integer> getRequiredInt(String name) {
        Optional<Integer> parsed = parseInt(name);
        return number(name, parsed, parsed.isPresent() ? null : missing(name, 0), 0);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public Param<Boolean> getBoolean(String name, boolean defaultValue) {
        Optional<Boolean> parsed = parseBoolean(name);
        return param(name, parsed, defaultValue);
    }

    public Param<Boolean> getOptionalBoolean(String name) {
        Optional<Boolean> parsed = parseBoolean(name);
        return param(name, parsed, null);
    }

    public Param<Boolean> getRequiredBoolean(String name) {
        Optional<Boolean> parsed = parseBoolean(name);
        return param(name, parsed, parsed.isPresent() ? null : missing(name, false));
    }

    public Param<String> getString(String name, String defaultValue) {
        Optional<String> parsed = parseString(name);
        return param(name, parsed, defaultValue);
    }

    public Param<String> getOptionalString(String name) {
        Optional<String> parsed = parseString(name);
        return param(name, parsed, null);
    }

    public Param<String> getRequiredString(String name) {
        Optional<String> parsed = parseString(name);
        return param(name, parsed, parsed.isPresent() ? null : missing(name, ""));
    }

    public <E extends Enum<E>> Param<E> getEnum(String name, Class<E> enumClass, E defaultValue) {
        Optional<E> parsed = parseEnum(name, enumClass);
        return param(name, parsed, defaultValue);
    }

    public <E extends Enum<E>> Param<E> getOptionalEnum(String name, Class<E> enumClass) {
        Optional<E> parsed = parseEnum(name, enumClass);
        return param(name, parsed, null);
    }

    public <E extends Enum<E>> Param<E> getRequiredEnum(String name, Class<E> enumClass) {
        Optional<E> parsed = parseEnum(name, enumClass);
        return param(name, parsed, parsed.isPresent() ? null : missing(name, null));
    }

    private Optional<Double> parseDouble(String name) {
        ConfigValue value = lookup(name);
        if (value == null) {
            return Optional.empty();
        }
        if (value.quoted() || !DECIMAL.matcher(value.raw()).matches()) {
            report(invalid(name, value, "must be a number"));
            return Optional.empty();
        }
        double parsed = Double.parseDouble(value.raw());
        if (!Double.isFinite(parsed)) {
            report(invalid(name, value, "is out of range"));
            return Optional.empty();
        }
        return Optional.of(parsed);
    }

    private Optional<Long> parseLong(String name) {
        ConfigValue value = lookup(name);
        if (value == null) {
            return Optional.empty();
        }
        if (value.quoted() || !INTEGER.matcher(value.raw()).matches()) {
            report(invalid(name, value, "must be an integer"));
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(value.raw()));
        } catch (NumberFormatException e) {
            report(invalid(name, value, "is out of range"));
            return Optional.empty();
        }
    }

    private Optional<Integer> parseInt(String name) {
        ConfigValue value = lookup(name);
        if (value == null) {
            return Optional.empty();
        }
        if (value.quoted() || !INTEGER.matcher(value.raw()).matches()) {
            report(invalid(name, value, "must be an integer"));
            return Optional.empty();
        }
        try {
            return Optional.of(Integer.parseInt(value.raw()));
        } catch (NumberFormatException e) {
            report(invalid(name, value, "is out of range"));
            return Optional.empty();
        }
    }

    private Optional<Boolean> parseBoolean(String name) {
        ConfigValue value = lookup(name);
        if (value == null) {
            return Optional.empty();
        }
        if (!value.quoted()) {
            if (value.raw().equalsIgnoreCase("true")) {
                return Optional.of(true);
            }
            if (value.raw().equalsIgnoreCase("false")) {
                return Optional.of(false);
            }
        }
        report(invalid(name, value, "must be true or false"));
        return Optional.empty();
    }

    private Optional<String> parseString(String name) {
        ConfigValue value = lookup(name);
        return value == null ? Optional.empty() : Optional.of(value.raw());
    }

    private <E extends Enum<E>> Optional<E> parseEnum(String name, Class<E> enumClass) {
        ConfigValue value = lookup(name);
        if (value == null) {
            return Optional.empty();
        }
        for (E constant : enumClass.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(value.raw())) {
                return Optional.of(constant);
            }
        }
        String allowed = Arrays.stream(enumClass.getEnumConstants())
                .map(Enum::name)
                .collect(Collectors.joining(", "));
        report(invalid(name, value, "must be one of: " + allowed));
        return Optional.empty();
    }

    private <V> Param<V> param(String name, Optional<V> parsed, V fallback) {
        return new Param<>(this, name, parsed.orElse(fallback), parsed.isPresent() ? values.get(name) : null);
    }

    public void requireNoUnknownKeys() {
        List<String> unknown = new ArrayList<>();
        for (String name : values.keySet()) {
            if (!readNames.contains(name)) {
                unknown.add(name);
            }
        }
        if (unknown.isEmpty()) {
            return;
        }
        String known = readNames.isEmpty() ? "none" : String.join(", ", readNames);
        report(error(values.get(unknown.getFirst()),
                "Unknown parameter(s) " + String.join(", ", unknown) + ". Known parameters: " + known + "."));
    }

    @Override
    public String toString() {
        return values.toString();
    }

    // Marks the parameter as read; returns null when it is missing or empty
    private ConfigValue lookup(String name) {
        readNames.add(name);
        ConfigValue value = values.get(name);
        return value == null || isNull(value) ? null : value;
    }

    private static boolean isNull(ConfigValue value) {
        String raw = value.raw();
        return !value.quoted() && (raw.isEmpty() || raw.equals("~") || raw.equalsIgnoreCase("null"));
    }

    private <T extends Number & Comparable<T>> NumberParam<T> number(String name, Optional<T> parsed, T fallback, T zero) {
        return new NumberParam<>(this, name, parsed.orElse(fallback), parsed.isPresent() ? values.get(name) : null, zero);
    }

    void reportInvalid(String name, ConfigValue value, String requirement) {
        report(invalid(name, value, requirement));
    }

    private void report(SnnParseException e) {
        if (!collecting) {
            throw e;
        }
        errors.addAll(e.getErrors());
    }

    private <V> V missing(String name, V placeholder) {
        ConfigValue value = values.get(name);
        if (value == null || isNull(value)) {
            String message = "Missing required parameter '" + name + "'.";
            report(line > 0 ? new SnnParseException(message, line, column) : new SnnParseException(message));
        }
        return placeholder;
    }

    private static SnnParseException invalid(String name, ConfigValue value, String requirement) {
        String got = value == null ? "" : ", got " + value;
        return error(value, "Parameter '" + name + "' " + requirement + got + ".");
    }

    private static SnnParseException error(ConfigValue value, String message) {
        return value != null && value.hasPosition()
                ? new SnnParseException(message, value.line(), value.column())
                : new SnnParseException(message);
    }
}
