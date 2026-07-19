package com.caffeine.nabiz.pricing;

import org.junit.jupiter.api.Test;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class PricingCoreDependencyTest {

    private static final Set<Class<?>> HANDLERS = Set.of(
            SegmentCondition.class,
            CategoryCondition.class,
            CampaignCondition.class,
            ProductCondition.class,
            PercentageDiscountEffect.class,
            FixedDiscountEffect.class);

    @Test
    void conditionAndEffectHandlersDoNotDependOnJpaEntitiesOrRepositories() {
        Set<Class<?>> referencedTypes = HANDLERS.stream()
                .flatMap(this::declaredSignatureTypes)
                .collect(Collectors.toSet());

        assertThat(referencedTypes)
                .noneMatch(type -> type.getPackageName().startsWith("com.caffeine.nabiz.repository"))
                .noneMatch(type -> type.getPackageName().startsWith("com.caffeine.nabiz.model"))
                .noneMatch(type -> type.getPackageName().startsWith("com.caffeine.nabiz.pricing.persistence"))
                .noneMatch(type -> type.getPackageName().startsWith("jakarta.persistence"))
                .noneMatch(type -> type.getPackageName().startsWith("org.springframework"));
    }

    private Stream<Class<?>> declaredSignatureTypes(Class<?> type) {
        Stream<Type> fieldTypes = Arrays.stream(type.getDeclaredFields())
                .map(field -> field.getGenericType());
        Stream<Type> constructorTypes = Arrays.stream(type.getDeclaredConstructors())
                .flatMap(constructor -> Arrays.stream(constructor.getGenericParameterTypes()));
        Stream<Type> methodTypes = Arrays.stream(type.getDeclaredMethods())
                .flatMap(method -> Stream.concat(
                        Stream.of(method.getGenericReturnType()),
                        Arrays.stream(method.getGenericParameterTypes())));

        return Stream.of(fieldTypes, constructorTypes, methodTypes)
                .flatMap(stream -> stream)
                .flatMap(this::classesIn);
    }

    private Stream<Class<?>> classesIn(Type type) {
        if (type instanceof Class<?> concreteType) {
            return Stream.of(concreteType);
        }
        if (type instanceof ParameterizedType parameterizedType) {
            return Stream.concat(
                    classesIn(parameterizedType.getRawType()),
                    Arrays.stream(parameterizedType.getActualTypeArguments()).flatMap(this::classesIn));
        }
        if (type instanceof GenericArrayType arrayType) {
            return classesIn(arrayType.getGenericComponentType());
        }
        if (type instanceof WildcardType wildcardType) {
            return Stream.concat(
                    Arrays.stream(wildcardType.getUpperBounds()).flatMap(this::classesIn),
                    Arrays.stream(wildcardType.getLowerBounds()).flatMap(this::classesIn));
        }
        return Stream.empty();
    }
}
