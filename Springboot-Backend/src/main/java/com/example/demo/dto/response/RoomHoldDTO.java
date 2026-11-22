package com.example.demo.dto.response;

import java.time.Instant;

public record RoomHoldDTO(
    Integer roomId,
    Integer floor,
    Instant expiresAt
) {}
