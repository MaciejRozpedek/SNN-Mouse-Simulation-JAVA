package com.macroz.snnmousesimulation.exception;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

public final class ConfigErrorCollector {

    private final List<ConfigError> errors = new ArrayList<>();

    public void collect(Runnable step) {
        collect(() -> {
            step.run();
            return null;
        });
    }

    public <T> T collect(Supplier<T> step) {
        try {
            return step.get();
        } catch (SnnParseException e) {
            errors.addAll(e.getErrors());
            return null;
        }
    }

    public void throwIfAny() {
        if (!errors.isEmpty()) {
            errors.sort(Comparator.comparing(ConfigError::line, Comparator.nullsFirst(Comparator.<Integer>naturalOrder()))
                    .thenComparing(ConfigError::column, Comparator.nullsFirst(Comparator.<Integer>naturalOrder())));
            throw new SnnParseException(errors);
        }
    }
}
