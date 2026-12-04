package com.macroz.snnmousesimulation.config.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Constrains the numeric bounds of a strategy parameter field.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ParamRange {
    double min() default Double.NEGATIVE_INFINITY;

    boolean minInclusive() default true;

    double max() default Double.POSITIVE_INFINITY;

    boolean maxInclusive() default true;
}
