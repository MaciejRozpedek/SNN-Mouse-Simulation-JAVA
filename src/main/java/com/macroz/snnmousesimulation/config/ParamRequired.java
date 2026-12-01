package com.macroz.snnmousesimulation.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a strategy parameter field as required when no {@link ParamDefault} is provided.
 * Primitive fields without {@link ParamDefault} are required automatically.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ParamRequired {
}
