package com.macroz.snnmousesimulation.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the human-readable UI display name for a strategy parameter.
 * If omitted or blank, the parameter key is used.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ParamName {
    String value() default "";
}
