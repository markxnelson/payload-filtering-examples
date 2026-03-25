package com.example.gateway;

import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyResponseBodyGatewayFilterFactory;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayConfig {

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder,
                               ModifyResponseBodyGatewayFilterFactory modifyResponseBody) {
        return builder.routes()
                .route("student-service", r -> r
                        .path("/student/**")
                        .filters(f -> f.filter(
                                modifyResponseBody.apply(config -> config
                                        .setRewriteFunction(String.class, String.class, new StudentResponseRewriter())
                                )
                        ))
                        .uri("http://localhost:8080"))
                .build();
    }
}
