package com.pdms.common.web;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class RequestTraceFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Request-ID";
    private static final Logger log = LoggerFactory.getLogger(RequestTraceFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String id = UUID.randomUUID().toString();
        long start = System.nanoTime();
        response.setHeader(HEADER,id);
        request.setAttribute(HEADER,id);
        try (var ignored = MDC.putCloseable("requestId",id)) {
            try {
                chain.doFilter(request,response);
            } finally {
                // Log the route template only. Raw paths, query strings and bodies may contain identifiers.
                Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                log.info("requestId={} method={} route={} status={} durationMs={}",id,request.getMethod(),
                        route==null ? "unmapped" : route,response.getStatus(),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
            }
        }
    }
}
