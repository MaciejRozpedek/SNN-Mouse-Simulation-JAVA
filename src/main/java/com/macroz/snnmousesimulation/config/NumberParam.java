package com.macroz.snnmousesimulation.config;

import java.util.function.Predicate;

public final class NumberParam<T extends Number & Comparable<T>> extends Param<T> {

    private final T zero;

    NumberParam(ConfigParams owner, String name, T value, ConfigValue source, T zero) {
        super(owner, name, value, source);
        this.zero = zero;
    }

    @Override
    public NumberParam<T> check(Predicate<T> valid, String requirement) {
        super.check(valid, requirement);
        return this;
    }

    public NumberParam<T> positive() {
        return check(value -> value.compareTo(zero) > 0, "must be positive");
    }

    public NumberParam<T> nonNegative() {
        return check(value -> value.compareTo(zero) >= 0, "must be non-negative");
    }

    public NumberParam<T> atLeast(T min) {
        return check(value -> value.compareTo(min) >= 0, "must be at least " + min);
    }

    public NumberParam<T> atMost(T max) {
        return check(value -> value.compareTo(max) <= 0, "must be at most " + max);
    }

    public NumberParam<T> between(T min, T max) {
        return check(value -> value.compareTo(min) >= 0 && value.compareTo(max) <= 0, "must be between " + min + " and " + max);
    }
}
