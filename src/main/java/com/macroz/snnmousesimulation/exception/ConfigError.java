package com.macroz.snnmousesimulation.exception;

public record ConfigError(
        String message,
        Integer line,
        Integer column
) {
}
