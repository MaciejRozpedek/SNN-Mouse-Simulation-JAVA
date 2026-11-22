package com.macroz.snnmousesimulation.exception;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ConfigErrorCollector {

    private final List<ConfigError> errors = new ArrayList<>();

    public void collect(Runnable step) {
        try {
            step.run();
        } catch (SnnParseException e) {
            errors.addAll(e.getErrors());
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
