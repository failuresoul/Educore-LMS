package com.educore.lms.progress;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * Registers {@link ShallowEtagHeaderFilter} exclusively for {@code /api/progress/*}
 * so polling clients receive HTTP 304 Not Modified when progress data has not changed.
 */
@Configuration
public class ProgressEtagConfig {

    @Bean
    public FilterRegistrationBean<ShallowEtagHeaderFilter> progressShallowEtagHeaderFilter() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new ShallowEtagHeaderFilter());
        registration.addUrlPatterns("/api/progress/*");
        registration.setName("progressEtagFilter");
        return registration;
    }
}
