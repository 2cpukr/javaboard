package com.javaboard.config;

import org.springframework.aot.generate.GenerationContext;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.aot.AbstractAotProcessor;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.data.jpa.repository.config.JpaRepositoryConfigExtension.JpaRepositoryRegistrationAotProcessor;
import org.springframework.data.repository.config.AotRepositoryContext;
import org.springframework.data.util.TypeCollector;
import org.springframework.data.util.TypeUtils;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Makes the build of the jar faster ({@code processAot}, {@link PreparedStart}). For every repository Spring Data reads
 * all classes of the application again to find the entities, always the same ones; with some hundred repositories that
 * was half of the step. Here the first repository looks and the others use what it found; what differs between them,
 * the types in their own methods, is still read for each. Only used while the jar is built, never by a running site.
 */
public class SharedEntityScan extends JpaRepositoryRegistrationAotProcessor {

    private Set<Class<?>> types;
    private Set<MergedAnnotation<Annotation>> annotations;

    @Override
    protected void configureTypeContributions(AotRepositoryContext repository, GenerationContext generation) {
        if (types == null) {
            types = repository.getResolvedTypes();
            annotations = repository.getResolvedAnnotations();
            super.configureTypeContributions(repository, generation);
        } else {
            super.configureTypeContributions(withFound(repository), generation);
        }
    }

    /** The repository's context, answering with the types and annotations found before instead of looking again. */
    private AotRepositoryContext withFound(AotRepositoryContext repository) {
        var information = repository.getRepositoryInformation();
        var repositoryInterface = information.getRepositoryInterface();
        Set<Class<?>> allTypes = new LinkedHashSet<>(types);
        information.getQueryMethods().stream()
                .flatMap(method -> TypeUtils.resolveTypesInSignature(repositoryInterface, method).stream())
                .flatMap(type -> TypeCollector.inspect(type).list().stream())
                .forEach(allTypes::add);
        Set<MergedAnnotation<Annotation>> allAnnotations = new LinkedHashSet<>(annotations);
        allAnnotations.addAll(TypeUtils.resolveUsedAnnotations(repositoryInterface));
        return (AotRepositoryContext) Proxy.newProxyInstance(AotRepositoryContext.class.getClassLoader(),
                new Class<?>[]{AotRepositoryContext.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getResolvedTypes" -> allTypes;
                    case "getResolvedAnnotations" -> allAnnotations;
                    default -> {
                        try {
                            yield method.invoke(repository, arguments);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                });
    }

    /** Puts this class in the place of Spring Data's own; added in main, and does nothing outside the build. */
    public static class AtTheBuild implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(ConfigurableApplicationContext context) {
            if (Boolean.getBoolean(AbstractAotProcessor.AOT_PROCESSING)) {
                context.addBeanFactoryPostProcessor(AtTheBuild::replace);
            }
        }

        static void replace(ConfigurableListableBeanFactory beans) {
            for (var name : beans.getBeanDefinitionNames()) {
                if (beans.getBeanDefinition(name) instanceof AbstractBeanDefinition definition
                        && JpaRepositoryRegistrationAotProcessor.class.getName().equals(definition.getBeanClassName())) {
                    definition.setBeanClass(SharedEntityScan.class);
                }
            }
        }
    }
}
