package com.macroz.snnmousesimulation.config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extracts {@link StrategyMetadata} and {@link StrategyParamInfo} from strategy classes
 * using {@link StrategyName}, {@link ParamKey}, {@link ParamName}, {@link ParamDescription},
 * {@link ParamDefault}, {@link ParamRequired}, and {@link ParamRange}.
 */
public final class StrategyParamExtractor {

    record ExtractedField(Field field, StrategyParamInfo info, Object typedDefault) {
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
        List<ExtractedField> fields = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();

        for (Class<?> type : hierarchy) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isSynthetic() || !isAnnotatedParam(field)) {
                    continue;
                }
                fields.add(extractField(strategyClass, field, seenKeys));
            }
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

    private static ExtractedField extractField(Class<?> strategyClass, Field field, Set<String> seenKeys) {
        ParamKey keyAnnotation = field.getAnnotation(ParamKey.class);
        ParamName nameAnnotation = field.getAnnotation(ParamName.class);
        ParamDescription descriptionAnnotation = field.getAnnotation(ParamDescription.class);
        ParamDefault defaultAnnotation = field.getAnnotation(ParamDefault.class);
        boolean hasRequiredAnnotation = field.isAnnotationPresent(ParamRequired.class);

        if (defaultAnnotation != null && hasRequiredAnnotation) {
            throw new IllegalStateException(
                    "Field " + strategyClass.getName() + "." + field.getName()
                            + " cannot have both @ParamDefault and @ParamRequired.");
        }

        String paramKey = (keyAnnotation != null && !keyAnnotation.value().isBlank())
                ? keyAnnotation.value()
                : field.getName();
        if (!seenKeys.add(paramKey)) {
            throw new IllegalStateException(
                    "Duplicate parameter key '" + paramKey + "' in " + strategyClass.getName());
        }

        String paramName = (nameAnnotation != null && !nameAnnotation.value().isBlank())
                ? nameAnnotation.value()
                : paramKey;
        String description = descriptionAnnotation != null ? descriptionAnnotation.value() : "";
        boolean required = hasRequiredAnnotation
                || (defaultAnnotation == null && field.getType().isPrimitive());

        Class<?> fieldType = field.getType();
        ParamType paramType = resolveParamType(strategyClass, field, fieldType);
        List<String> enumValues = paramType == ParamType.ENUM
                ? Arrays.stream(fieldType.getEnumConstants()).map(constant -> ((Enum<?>) constant).name()).toList()
                : null;

        ParamRangeInfo range = ParamRangeInfo.from(field.getAnnotation(ParamRange.class));
        if (range != null && paramType != ParamType.NUMBER) {
            throw new IllegalStateException(
                    "@ParamRange is only supported on numeric fields, found on "
                            + strategyClass.getName() + "." + field.getName());
        }

        Object typedDefault = defaultAnnotation == null
                ? null
                : parseDefault(strategyClass, field, paramKey, defaultAnnotation.value(), range);
        Object serializedDefault = typedDefault instanceof Enum<?> enumValue ? enumValue.name() : typedDefault;

        StrategyParamInfo info = new StrategyParamInfo(
                paramKey,
                paramName,
                paramType,
                description,
                required,
                serializedDefault,
                enumValues,
                range);
        return new ExtractedField(field, info, typedDefault);
    }

    private static boolean isAnnotatedParam(Field field) {
        return field.isAnnotationPresent(ParamKey.class)
                || field.isAnnotationPresent(ParamName.class)
                || field.isAnnotationPresent(ParamDescription.class)
                || field.isAnnotationPresent(ParamDefault.class)
                || field.isAnnotationPresent(ParamRequired.class)
                || field.isAnnotationPresent(ParamRange.class);
    }

    private static ParamType resolveParamType(Class<?> strategyClass, Field field, Class<?> fieldType) {
        if (fieldType.isEnum()) {
            return ParamType.ENUM;
        }
        if (isNumberType(fieldType)) {
            return ParamType.NUMBER;
        }
        if (fieldType == boolean.class || fieldType == Boolean.class) {
            return ParamType.BOOLEAN;
        }
        if (fieldType == String.class || CharSequence.class.isAssignableFrom(fieldType)) {
            return ParamType.STRING;
        }
        throw new IllegalStateException(
                "Unsupported parameter field type '" + fieldType.getName()
                        + "' on " + strategyClass.getName() + "." + field.getName());
    }

    private static Object parseDefault(
            Class<?> strategyClass,
            Field field,
            String key,
            String rawDefault,
            ParamRangeInfo range) {
        boolean quoted = field.getType() == String.class;
        ConfigParams probe = new ConfigParams(Map.of(key, new ConfigValue(rawDefault, quoted, 0, 0)));
        try {
            return AnnotatedStrategyFactory.readFieldValue(probe, field, key, false, null, range);
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Invalid @ParamDefault(\"" + rawDefault + "\") on "
                            + strategyClass.getName() + "." + field.getName() + ": " + e.getMessage(),
                    e);
        }
    }

    private static boolean isNumberType(Class<?> fieldType) {
        return fieldType == byte.class
                || fieldType == short.class
                || fieldType == int.class
                || fieldType == long.class
                || fieldType == float.class
                || fieldType == double.class
                || Number.class.isAssignableFrom(fieldType);
    }

    private static String humanizeTypeKey(String typeKey) {
        return Arrays.stream(typeKey.split("_"))
                .filter(part -> !part.isEmpty())
                .map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT)
                        + part.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }
}
