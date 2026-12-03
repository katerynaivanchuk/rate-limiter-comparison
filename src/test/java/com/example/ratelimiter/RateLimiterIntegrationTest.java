package com.example.ratelimiter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

public abstract class RateLimiterIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    public void thirdRequestIsRejected() throws Exception {
        mockMvc.perform(get("/hello").with(from("10.0.0.2"))).andExpect(status().isOk());

        mockMvc.perform(get("/hello").with(from("10.0.0.2"))).andExpect(status().isOk());

        mockMvc.perform(get("/hello").with(from("10.0.0.2"))).andExpect(status().isTooManyRequests());
    }

    @Test
    public void requestsFromDifferentClients() throws Exception {
        mockMvc.perform(get("/hello").with(from("10.0.0.3"))).andExpect(status().isOk());

        mockMvc.perform(get("/hello").with(from("10.0.0.3"))).andExpect(status().isOk());

        mockMvc.perform(get("/hello").with(from("10.0.0.3"))).andExpect(status().isTooManyRequests());

        mockMvc.perform(get("/hello").with(from("10.0.0.4"))).andExpect(status().isOk());
    }

    @Test
    public void expectedEmptyBodyFromRequest() throws Exception {

        mockMvc.perform(get("/hello").with(from("10.0.0.5"))).andExpect(status().isOk());

        mockMvc.perform(get("/hello").with(from("10.0.0.5"))).andExpect(status().isOk());

        mockMvc.perform(get("/hello").with(from("10.0.0.5"))).andExpect(status().isTooManyRequests())
                .andExpect(content().string(""));
    }

    @Test
    public void expectedNotEmptyBodyFromRequest() throws Exception {
        mockMvc.perform(get("/hello").with(from("10.0.0.6"))).andExpect(status().isOk())
                .andExpect(content().string("hello"));
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    @Test
    public void testRateLimiterWithRetryAfter() throws Exception {
        mockMvc.perform(get("/hello")
                .with(from("10.0.0.7")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Retry-After"));

        mockMvc.perform(get("/hello")
                        .with(from("10.0.0.7")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Retry-After"));

        mockMvc.perform(get("/hello")
                        .with(from("10.0.0.7")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
