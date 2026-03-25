package com.example.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

public class StudentResponseRewriter implements RewriteFunction<String, String> {

    private static final List<String> FIELDS_TO_REMOVE = List.of("email", "phone", "dateOfBirth");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Publisher<String> apply(ServerWebExchange exchange, String body) {
        try {
            ObjectNode node = (ObjectNode) objectMapper.readTree(body);
            node.remove(FIELDS_TO_REMOVE);
            return Mono.just(objectMapper.writeValueAsString(node));
        } catch (Exception e) {
            return Mono.just(body);
        }
    }
}
