package com.javaboard.config;

import com.javaboard.domain.board.Article;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aot.generate.DefaultGenerationContext;
import org.springframework.aot.generate.InMemoryGeneratedFiles;
import org.springframework.aot.generate.NameGenerator;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.context.aot.AbstractAotProcessor;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.data.jpa.repository.config.JpaRepositoryConfigExtension;
import org.springframework.data.repository.config.AotRepositoryContext;
import org.springframework.data.repository.core.RepositoryInformation;
import org.springframework.javapoet.ClassName;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** The build looks for the entities once, not once for every repository. */
class SharedEntityScanTest {

    interface Projection {
        String getTitle();
    }

    interface Repository {
        Projection findTitle();
    }

    @AfterEach
    void clear() {
        System.clearProperty(AbstractAotProcessor.AOT_PROCESSING);
    }

    /** Fails when a new Spring Data names another class, and the build would quietly be slow again. */
    @Test
    void takesThePlaceOfSpringDatasOwnAtTheBuild() {
        System.setProperty(AbstractAotProcessor.AOT_PROCESSING, "true");
        assertThat(processorAfterStart()).isEqualTo(SharedEntityScan.class.getName());
    }

    @Test
    void aRunningSiteKeepsSpringDatasOwn() {
        assertThat(processorAfterStart()).isEqualTo(springDatasOwn().getName());
    }

    private static Class<?> springDatasOwn() {
        return new JpaRepositoryConfigExtension().getRepositoryAotProcessor();
    }

    private static String processorAfterStart() {
        try (var context = new GenericApplicationContext()) {
            context.registerBeanDefinition("processor",
                    BeanDefinitionBuilder.rootBeanDefinition(springDatasOwn()).setLazyInit(true).getBeanDefinition());
            new SharedEntityScan.AtTheBuild().initialize(context);
            context.getBeanFactoryPostProcessors().forEach(each -> each.postProcessBeanFactory(context.getBeanFactory()));
            return context.getBeanFactory().getBeanDefinition("processor").getBeanClassName();
        }
    }

    @Test
    void theSecondRepositoryUsesWhatTheFirstFound() throws Exception {
        var scan = new SharedEntityScan();
        var generation = new DefaultGenerationContext(new NameGenerator(ClassName.get(getClass())),
                new InMemoryGeneratedFiles());
        var first = repository(Article.class);
        doReturn(Set.of(Article.class)).when(first).getResolvedTypes();
        scan.configureTypeContributions(first, generation);

        var second = repository(Article.class);
        scan.configureTypeContributions(second, generation);

        verify(second, never()).getResolvedTypes();
        verify(second, never()).getResolvedAnnotations();
        verify(second, atLeastOnce()).typeConfiguration(eq(Article.class), any());
        assertThat(generation.getRuntimeHints().reflection().typeHints().map(hint -> hint.getType().getName()))
                .as("the types in its own methods are still read").contains(Projection.class.getName());
    }

    private static AotRepositoryContext repository(Class<?> entity) throws Exception {
        var information = mock(RepositoryInformation.class);
        doReturn(entity).when(information).getDomainType();
        doReturn(Set.of()).when(information).getAlternativeDomainTypes();
        doReturn(Repository.class).when(information).getRepositoryInterface();
        doReturn(Projection.class).when(information).getReturnedDomainClass(any());
        doReturn(List.of(Repository.class.getMethod("findTitle"))).when(information).getQueryMethods();
        var context = mock(AotRepositoryContext.class);
        doReturn(information).when(context).getRepositoryInformation();
        return context;
    }
}
