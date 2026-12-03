package com.example.platform.config;

import com.example.platform.security.AdminPathsFilter;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.web.ApiVersionFilter;
import com.example.platform.web.PlatformExceptionHandler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

/** Error format, Caller parameters and admin paths for servlet services. */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(PlatformProperties.class)
public class PlatformWebAutoConfiguration {

    @Bean
    PlatformExceptionHandler platformExceptionHandler() {
        return new PlatformExceptionHandler();
    }

    @Bean
    WebMvcConfigurer platformCallerResolver() {
        return new WebMvcConfigurer() {
            @Override
            public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                resolvers.add(new CallerArgumentResolver());
            }
        };
    }

    @Bean
    FilterRegistrationBean<ApiVersionFilter> platformApiVersionFilter(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping) {
        FilterRegistrationBean<ApiVersionFilter> registration =
                new FilterRegistrationBean<>(new ApiVersionFilter(mapping));
        registration.setOrder(10);
        return registration;
    }

    @Bean
    FilterRegistrationBean<AdminPathsFilter> platformAdminPathsFilter(PlatformProperties properties) {
        PlatformProperties.Security s = properties.getSecurity();
        FilterRegistrationBean<AdminPathsFilter> registration =
                new FilterRegistrationBean<>(new AdminPathsFilter(s.getAdminPaths(), s.getAdminWritePaths()));
        registration.setEnabled(!s.getAdminPaths().isEmpty() || !s.getAdminWritePaths().isEmpty());
        registration.setOrder(0);
        return registration;
    }
}
