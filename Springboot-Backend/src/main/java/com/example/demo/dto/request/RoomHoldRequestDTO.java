package com.example.demo.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record RoomHoldRequestDTO(
    @NotNull LocalDate checkInDate,
    @NotNull LocalDate checkOutDate,
    @NotNull @Min(1) Integer guestCount,
    @NotNull @Valid ClientReferenceDTO client,
    @NotNull @Valid BookingRoomReferenceDTO room
) {}
