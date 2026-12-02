package com.macroz.snnmousesimulation.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extracts {@link StrategyMetadata} and {@link StrategyParamInfo} from strategy classes
 * using {@link StrategyName}, {@link StrategyParam}, {@link ParamRequired}, and {@link ParamRange}.
 */
public final class StrategyParamExtractor {

    record ExtractedField(Field field, StrategyParamInfo info) {
    }

    private StrategyParamExtractor() {
    }

    public static List<StrategyParamInfo> extract(Class<?> strategyClass) {
        return extractFields(strategyClass).stream()
                .map(ExtractedField::info)
                .toList();
    }

    public static String extractStrategyName(String typeKey, Class<?> strategyClass) {
        if (strategyClass != null) {
            StrategyName annotation = strategyClass.getAnnotation(StrategyName.class);
            if (annotation != null && !annotation.value().isBlank()) {
                return annotation.value();
            }
        }
        return humanizeTypeKey(typeKey);
    }

    static List<ExtractedField> extractFields(Class<?> strategyClass) {
        List<Class<?>> hierarchy = hierarchyTopDown(strategyClass);
        List<Field> paramFields = new ArrayList<>();

        for (Class<?> type : hierarchy) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isSynthetic() || !isAnnotatedParam(strategyClass, field)) {
                    continue;
                }
                paramFields.add(field);
            }
        }
        if (paramFields.isEmpty()) {
            return List.of();
        }

        Object prototype = instantiatePrototype(strategyClass);
        List<ExtractedField> fields = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (Field field : paramFields) {
            fields.add(extractField(strategyClass, field, seenKeys, prototype));
        }
        return List.copyOf(fields);
    }

    static List<Class<?>> hierarchyTopDown(Class<?> strategyClass) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> current = strategyClass; current != null && current != Object.class; current = current.getSuperclass()) {
            hierarchy.add(current);
        }
        Collections.reverse(hierarchy);
        return hierarchy;
    }

    private static ExtractedField extractField(
            Class<?> strategyClass,
            Field field,
            Set<String> seenKeys,
            Object prototype) {
        StrategyParam param = field.getAnnotation(StrategyParam.class);
        boolean required = field.isAnnotationPresent(ParamRequired.class);
        String fieldName = strategyClass.getName() + "." + field.getName();

        if (param.key().isBlank() || param.name().isBlank() || param.description().isBlank()) {
            throw new IllegalStateException(
                    "Field " + fieldName + " must have a non-blank key, name and description.");
        }
        if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) {
            throw new IllegalStateException("Parameter field " + fieldName + " must not be static or final.");
        }

        String paramKey = param.key();
        if (!seenKeys.add(paramKey)) {
            throw new IllegalStateException(
                    "Duplicate parameter key '" + paramKey + "' in " + strategyClass.getName());
        }

        Class<?> fieldType = field.getType();
        ParamType paramType = resolveParamType(strategyClass, field, fieldType);
        List<String> enumValues = paramType == ParamType.ENUM
                ? Arrays.stream(fieldType.getEnumConstants()).map(constant -> ((Enum<?>) constant).name()).toList()
                : null;

        ParamRangeInfo range = ParamRangeInfo.from(field.getAnnotation(ParamRange.class));
        if (range != null && paramType != ParamType.NUMBER && paramType != ParamType.INTEGER) {
            throw new IllegalStateException(
                    "@ParamRange is only supported on numeric fields, found on "
                            + strategyClass.getName() + "." + field.getName());
        }

        Object defaultValue = readDefault(field, prototype);
        if (required && !isZero(defaultValue)) {
            throw new IllegalStateException(
                    "Required parameter field " + fieldName + " must not have an initializer.");
        }
        if (!required && defaultValue != null && range != null && !range.test((Number) defaultValue)) {
            throw new IllegalStateException(
                    "Default value of " + fieldName + " " + range.requirementMessage() + ", got " + defaultValue + ".");
        }
        Object serializedDefault = required ? null
                : defaultValue instanceof Enum<?> enumValue ? enumValue.name() : defaultValue;

        StrategyParamInfo info = new StrategyParamInfo(
                paramKey,
                param.name(),
                paramType,
                param.description(),
                required,
                serializedDefault,
                enumValues,
                range);
        return new ExtractedField(field, info);
    }

    private static boolean isAnnotatedParam(Class<?> strategyClass, Field field) {
        if (field.isAnnotationPresent(StrategyParam.class)) {
            return true;
        }
        if (field.isAnnotationPresent(ParamRequired.class) || field.isAnnotationPresent(ParamRange.class)) {
            throw new IllegalStateException(
                    "Field " + strategyClass.getName() + "." + field.getName() + " needs @StrategyParam.");
        }
        return false;
    }

    private static ParamType resolveParamType(Class<?> strategyClass, Field field, Class<?> fieldType) {
        if (fieldType.isEnum()) {
            return ParamType.ENUM;
        }
        if (fieldType == double.class || fieldType == Double.class
                || fieldType == float.class || fieldType == Float.class) {
            return ParamType.NUMBER;
        }
        if (fieldType == int.class || fieldType == Integer.class
                || fieldType == long.class || fieldType == Long.class) {
            return ParamType.INTEGER;
        }
        if (fieldType == boolean.class || fieldType == Boolean.class) {
            return ParamType.BOOLEAN;
        }
        if (fieldType == String.class) {
            return ParamType.STRING;
        }
        throw new IllegalStateException(
                "Unsupported parameter field type '" + fieldType.getName()
                        + "' on " + strategyClass.getName() + "." + field.getName());
    }

    private static Object instantiatePrototype(Class<?> strategyClass) {
        try {
            return AnnotatedStrategyFactory.findNoArgConstructor(strategyClass).newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to instantiate " + strategyClass.getName(), e);
        }
    }

    private static Object readDefault(Field field, Object prototype) {
        try {
            field.setAccessible(true);
            return field.get(prototype);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read parameter field " + field.getName(), e);
        }
    }

    private static boolean isZero(Object value) {
        return value == null
                || Boolean.FALSE.equals(value)
                || (value instanceof Number number && number.doubleValue() == 0.0);
    }

    private static String humanizeTypeKey(String typeKey) {
        return Arrays.stream(typeKey.split("_"))
                .filter(part -> !part.isEmpty())
                .map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT)
                        + part.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }
}
