package com.mqclient.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityTokenFilter extends OncePerRequestFilter {

    @Value("${mq.client.auth-token:}")
    private String authToken;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (authToken == null || authToken.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        boolean isProtectedApi = (path.startsWith("/api/") && !"/api/health".equals(path)) || path.startsWith("/ws/");
        if (HttpMethod.OPTIONS.matches(request.getMethod()) || !isProtectedApi) {
            filterChain.doFilter(request, response);
            return;
        }

        String provided = request.getHeader("X-Auth-Token");
        if ((provided == null || provided.isBlank()) && path.startsWith("/ws/")) {
            provided = request.getParameter("token");
        }

        if (provided != null && MessageDigest.isEqual(
                authToken.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8))) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"Invalid or missing X-Auth-Token\"}");
    }
}
