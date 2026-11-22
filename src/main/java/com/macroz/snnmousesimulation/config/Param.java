package com.macroz.snnmousesimulation.config;

import java.util.function.Predicate;

public class Param<T> {

    private final ConfigParams owner;
    private final String name;
    private final T value;
    private final ConfigValue source;
    private boolean failed;

    Param(ConfigParams owner, String name, T value, ConfigValue source) {
        this.owner = owner;
        this.name = name;
        this.value = value;
        this.source = source;
    }

    public Param<T> check(Predicate<T> valid, String requirement) {
        if (source != null && !failed && !valid.test(value)) {
            failed = true;
            owner.reportInvalid(name, source, requirement);
        }
        return this;
    }

    public T get() {
        return value;
    }
}
