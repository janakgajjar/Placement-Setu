package com.placementsetu.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

@Order(Ordered.HIGHEST_PRECEDENCE)
public class DotenvApplicationContextInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        Map<String, Object> envProperties = DotenvLoader.load();
        if (!envProperties.isEmpty()) {
            applicationContext.getEnvironment().getPropertySources()
                    .addFirst(new MapPropertySource("dotenvProperties", envProperties));
        }
    }
}
