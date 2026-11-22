package com.example.demo.dto.response;

import java.time.Instant;

public record WompiCheckoutDTO(
    String url,
    Instant expiresAt
) {}
