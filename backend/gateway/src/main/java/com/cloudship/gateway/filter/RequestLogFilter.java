package com.cloudship.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * 极简请求日志过滤器：为每个请求生成 requestId，记录耗时与响应码。
 * SSE 请求的耗时会一直持续到流结束，恰好可以用来观察长连接生命周期。
 */
@Component
public class RequestLogFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String requestId = UUID.randomUUID().toString().substring(0, 8);
        exchange.getResponse().getHeaders().add("X-Request-Id", requestId);

        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getURI().getRawPath();
        long start = System.currentTimeMillis();

        return chain.filter(exchange).doFinally(signal -> {
            HttpStatusCode status = exchange.getResponse().getStatusCode();
            log.info("[{}] {} {} -> {} ({} ms, {})",
                    requestId,
                    method,
                    path,
                    status == null ? "-" : status.value(),
                    System.currentTimeMillis() - start,
                    signal);
        });
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
