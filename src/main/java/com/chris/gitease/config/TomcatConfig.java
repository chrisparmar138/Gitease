package com.chris.gitease.config;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TomcatConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> tomcatCustomizer() {
        return factory -> {
            factory.addConnectorCustomizers((Connector connector) -> {
                connector.setMaxPostSize(2000 * 1024 * 1024); // 2GB
                connector.setMaxParameterCount(100000);
                if (connector.getProtocolHandler() instanceof AbstractHttp11Protocol<?> protocol) {
                    protocol.setMaxSwallowSize(2000 * 1024 * 1024); // 2GB
                }
            });
        };
    }

    @Bean
    public org.springframework.boot.autoconfigure.web.servlet.DispatcherServletRegistrationBean dispatcherServletRegistration(
            org.springframework.web.servlet.DispatcherServlet dispatcherServlet) {
        org.springframework.boot.autoconfigure.web.servlet.DispatcherServletRegistrationBean registration = 
            new org.springframework.boot.autoconfigure.web.servlet.DispatcherServletRegistrationBean(dispatcherServlet, "/");
        
        org.springframework.boot.web.servlet.MultipartConfigFactory factory = new org.springframework.boot.web.servlet.MultipartConfigFactory();
        factory.setMaxFileSize(org.springframework.util.unit.DataSize.ofGigabytes(2));
        factory.setMaxRequestSize(org.springframework.util.unit.DataSize.ofGigabytes(2));
        
        registration.setMultipartConfig(factory.createMultipartConfig());
        registration.setName("dispatcherServlet");
        return registration;
    }
}
