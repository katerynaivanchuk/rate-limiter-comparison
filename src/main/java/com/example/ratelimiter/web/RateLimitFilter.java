package com.example.ratelimiter.web;

import com.example.ratelimiter.algorithm.RateLimitDecision;
import com.example.ratelimiter.algorithm.RateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;

    public RateLimitFilter(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String ip = request.getRemoteAddr();

        RateLimitDecision decision = rateLimiter.checkRequest(ip, System.currentTimeMillis());

        if(!decision.allowed()) {
            float seconds = ((float)decision.retryAfterMillis()) / 1000;
            int secondsToWait = (int) Math.max(Math.ceil(seconds), 1);
            response.setHeader(HttpHeaders.RETRY_AFTER, Integer.toString(secondsToWait));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return;
        }

        filterChain.doFilter(request, response);
    }
}
