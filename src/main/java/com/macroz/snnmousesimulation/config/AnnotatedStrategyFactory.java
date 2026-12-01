package com.macroz.snnmousesimulation.config;

import jakarta.annotation.PostConstruct;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Builds strategy instances from {@link ConfigParams} by populating annotated fields
 * and invoking any {@link PostConstruct} initialization methods.
 */
public final class AnnotatedStrategyFactory<T> implements Function<ConfigParams, T> {

    private final Class<T> strategyClass;
    private final Constructor<T> constructor;
    private final List<StrategyParamExtractor.ExtractedField> bindings;
    private final List<Method> postConstructMethods;

    private AnnotatedStrategyFactory(
            Class<T> strategyClass,
            Constructor<T> constructor,
            List<StrategyParamExtractor.ExtractedField> bindings,
            List<Method> postConstructMethods) {
        this.strategyClass = strategyClass;
        this.constructor = constructor;
        this.bindings = bindings;
        this.postConstructMethods = postConstructMethods;
    }

    public static <T> AnnotatedStrategyFactory<T> forClass(Class<T> strategyClass) {
        Constructor<T> constructor = findNoArgConstructor(strategyClass);
        List<StrategyParamExtractor.ExtractedField> bindings = StrategyParamExtractor.extractFields(strategyClass);
        for (StrategyParamExtractor.ExtractedField binding : bindings) {
            binding.field().setAccessible(true);
        }
        List<Method> postConstructMethods = findPostConstructMethods(strategyClass);
        return new AnnotatedStrategyFactory<>(strategyClass, constructor, bindings, postConstructMethods);
    }

    @Override
    public T apply(ConfigParams params) {
        T instance = instantiate();
        for (StrategyParamExtractor.ExtractedField binding : bindings) {
            StrategyParamInfo info = binding.info();
            Object value = readFieldValue(
                    params,
                    binding.field(),
                    info.key(),
                    info.required(),
                    binding.typedDefault(),
                    info.range());
            setField(instance, binding.field(), value);
        }
        if (!params.hasErrors()) {
            for (Method method : postConstructMethods) {
                invokePostConstruct(instance, method);
            }
        }
        return instance;
    }

    static Object readFieldValue(
            ConfigParams params,
            Field field,
            String key,
            boolean required,
            Object defaultValue,
            ParamRangeInfo range) {
        Class<?> type = field.getType();
        if (type == double.class || type == Double.class) {
            NumberParam<Double> param = defaultValue != null
                    ? params.getDouble(key, (Double) defaultValue)
                    : (required ? params.getRequiredDouble(key) : params.getOptionalDouble(key));
            return applyRange(param, range).get();
        }
        if (type == float.class || type == Float.class) {
            NumberParam<Double> param = defaultValue != null
                    ? params.getDouble(key, ((Float) defaultValue).doubleValue())
                    : (required ? params.getRequiredDouble(key) : params.getOptionalDouble(key));
            Double value = applyRange(param, range).get();
            return value == null ? null : value.floatValue();
        }
        if (type == long.class || type == Long.class) {
            NumberParam<Long> param = defaultValue != null
                    ? params.getLong(key, (Long) defaultValue)
                    : (required ? params.getRequiredLong(key) : params.getOptionalLong(key));
            return applyRange(param, range).get();
        }
        if (type == int.class || type == Integer.class) {
            NumberParam<Integer> param = defaultValue != null
                    ? params.getInt(key, (Integer) defaultValue)
                    : (required ? params.getRequiredInt(key) : params.getOptionalInt(key));
            return applyRange(param, range).get();
        }
        if (type == boolean.class || type == Boolean.class) {
            Param<Boolean> param = defaultValue != null
                    ? params.getBoolean(key, (Boolean) defaultValue)
                    : (required ? params.getRequiredBoolean(key) : params.getOptionalBoolean(key));
            return param.get();
        }
        if (type == String.class) {
            Param<String> param = defaultValue != null
                    ? params.getString(key, (String) defaultValue)
                    : (required ? params.getRequiredString(key) : params.getOptionalString(key));
            return param.get();
        }
        if (type.isEnum()) {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object value = readEnum(params, key, (Class) type, defaultValue, required);
            return value;
        }
        throw new IllegalStateException("Unsupported parameter field type: " + type.getName());
    }

    private static <E extends Enum<E>> E readEnum(
            ConfigParams params,
            String key,
            Class<E> enumType,
            Object defaultValue,
            boolean required) {
        Param<E> param = defaultValue != null
                ? params.getEnum(key, enumType, enumType.cast(defaultValue))
                : (required ? params.getRequiredEnum(key, enumType) : params.getOptionalEnum(key, enumType));
        return param.get();
    }

    private static <N extends Number & Comparable<N>> NumberParam<N> applyRange(
            NumberParam<N> param,
            ParamRangeInfo range) {
        if (range != null) {
            param.check(value -> value != null && range.test(value), range.requirementMessage());
        }
        return param;
    }

    private T instantiate() {
        try {
            return constructor.newInstance();
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("Failed to instantiate " + strategyClass.getName(), cause);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to instantiate " + strategyClass.getName(), e);
        }
    }

    private static void setField(Object instance, Field field, Object value) {
        if (value == null && field.getType().isPrimitive()) {
            return;
        }
        try {
            field.set(instance, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot set parameter field " + field.getName(), e);
        }
    }

    private static void invokePostConstruct(Object instance, Method method) {
        try {
            method.invoke(instance);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("Failed to initialize " + instance.getClass().getName(), cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot invoke @PostConstruct method " + method.getName(), e);
        }
    }

    private static <T> Constructor<T> findNoArgConstructor(Class<T> strategyClass) {
        try {
            Constructor<T> constructor = strategyClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(
                    "Strategy class " + strategyClass.getName() + " must declare a no-arg constructor.", e);
        }
    }

    private static List<Method> findPostConstructMethods(Class<?> strategyClass) {
        List<Method> methods = new ArrayList<>();
        for (Class<?> type : StrategyParamExtractor.hierarchyTopDown(strategyClass)) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.isAnnotationPresent(PostConstruct.class)) {
                    if (method.getParameterCount() != 0) {
                        throw new IllegalStateException(
                                "@PostConstruct method " + type.getName() + "." + method.getName()
                                        + " must take no parameters.");
                    }
                    method.setAccessible(true);
                    methods.add(method);
                }
            }
        }
        return List.copyOf(methods);
    }
}
