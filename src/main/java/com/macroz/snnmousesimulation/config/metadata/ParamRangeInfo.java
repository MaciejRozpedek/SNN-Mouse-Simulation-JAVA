package com.macroz.snnmousesimulation.config.metadata;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.macroz.snnmousesimulation.config.annotation.ParamRange;

/**
 * Numeric bounds metadata for a strategy parameter.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ParamRangeInfo(
        Double min,
        Boolean minInclusive,
        Double max,
        Boolean maxInclusive
) {

    public static ParamRangeInfo from(ParamRange annotation) {
        if (annotation == null) {
            return null;
        }
        if (Double.isNaN(annotation.min()) || Double.isNaN(annotation.max())) {
            throw new IllegalStateException("ParamRange bounds must not be NaN.");
        }
        boolean hasMin = Double.isFinite(annotation.min());
        boolean hasMax = Double.isFinite(annotation.max());
        if (!hasMin && !hasMax) {
            return null;
        }
        return new ParamRangeInfo(
                hasMin ? annotation.min() : null,
                hasMin ? annotation.minInclusive() : null,
                hasMax ? annotation.max() : null,
                hasMax ? annotation.maxInclusive() : null
        );
    }

    public boolean test(Number value) {
        double v = value.doubleValue();
        if (min != null && (Boolean.TRUE.equals(minInclusive) ? v < min : v <= min)) {
            return false;
        }
        if (max != null && (Boolean.TRUE.equals(maxInclusive) ? v > max : v >= max)) {
            return false;
        }
        return true;
    }

    public String requirementMessage() {
        if (min != null && max == null && min == 0.0) {
            return Boolean.TRUE.equals(minInclusive) ? "must be non-negative" : "must be positive";
        }
        if (min != null && max != null) {
            return "must be in range "
                    + (Boolean.TRUE.equals(minInclusive) ? "[" : "(")
                    + formatBound(min) + ", " + formatBound(max)
                    + (Boolean.TRUE.equals(maxInclusive) ? "]" : ")");
        }
        if (min != null) {
            return (Boolean.TRUE.equals(minInclusive) ? "must be at least " : "must be greater than ") + formatBound(min);
        }
        if (max != null) {
            return (Boolean.TRUE.equals(maxInclusive) ? "must be at most " : "must be less than ") + formatBound(max);
        }
        return "must be valid";
    }

    private static String formatBound(double value) {
        if (value == Math.rint(value) && Math.abs(value) < Long.MAX_VALUE) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }
}
