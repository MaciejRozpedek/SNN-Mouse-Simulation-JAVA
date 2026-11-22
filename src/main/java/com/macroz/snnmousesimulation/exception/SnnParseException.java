package com.macroz.snnmousesimulation.exception;

import lombok.Getter;
import org.yaml.snakeyaml.error.Mark;

import java.util.List;
import java.util.stream.Collectors;

@Getter
public class SnnParseException extends RuntimeException {

    private final List<ConfigError> errors;

    public SnnParseException(String message) {
        this(List.of(new ConfigError(message, null, null)));
    }

    // Constructor with Mark for line and column information in YAML
    public SnnParseException(String message, Mark mark) {
        this(List.of(mark != null
                ? new ConfigError(message, mark.getLine() + 1, mark.getColumn() + 1)
                : new ConfigError(message, null, null)));
    }

    // Line and column are 1-based
    public SnnParseException(String message, int line, int column) {
        this(List.of(new ConfigError(message, line, column)));
    }

    public SnnParseException(List<ConfigError> errors) {
        super(errors.stream().map(SnnParseException::buildMessage).collect(Collectors.joining("\n")));
        this.errors = List.copyOf(errors);
    }

    private static String buildMessage(ConfigError error) {
        return error.line() == null
                ? error.message()
                : String.format("Parse error (line: %d, column: %d): %s", error.line(), error.column(), error.message());
    }
}
