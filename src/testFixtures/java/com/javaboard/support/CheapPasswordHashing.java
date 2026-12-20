package com.javaboard.support;

import com.javaboard.security.password.MigratedPasswordEncoder;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Makes the site's password encoder hash with bcrypt cost 4 instead of {@link MigratedPasswordEncoder#STRENGTH} in
 * test contexts. The tests sign in and make members hundreds of times, and bcrypt at cost 10 was about a quarter of the
 * whole suite's time; the check is the same bcrypt code (a hash of either cost matches), only with fewer rounds. The
 * production cost is pinned by {@code MigratedPasswordEncoderTest}. Registered for every test context in
 * {@code META-INF/spring.factories}, so the context cache keys do not change; site repositories add it the same way.
 */
public class CheapPasswordHashing implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    /** bcrypt's lowest cost. */
    static final int TEST_STRENGTH = 4;

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        context.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof MigratedPasswordEncoder encoder ? encoder.withStrength(TEST_STRENGTH) : bean;
            }
        });
    }
}
