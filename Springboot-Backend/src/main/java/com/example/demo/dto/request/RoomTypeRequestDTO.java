package com.example.demo.dto.request;

import com.example.demo.entities.RoomType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/**
 * Recibe los datos editables del tipo de habitación y sus imágenes.
 * El servicio comprueba la unicidad del nombre y normaliza las direcciones recibidas.
 */
@Data
public class RoomTypeRequestDTO {
    @NotBlank(message = "Enter the room type name.")
    @Size(
        max = 50,
        message = "The name cannot exceed 50 characters."
    )
    private String name;

    @NotBlank(message = "Enter a description.")
    @Size(
        max = 500,
        message = "The description cannot exceed 500 characters."
    )
    private String description;

    @NotNull(message = "Enter the price per night.")
    @Positive(message = "The price per night must be greater than zero.")
    @Digits(
        integer = 8,
        fraction = 2,
        message = "Enter a price of up to 99,999,999.99 with at most two decimals."
    )
    private BigDecimal nightlyPrice;

    @NotNull(message = "Enter the maximum capacity.")
    @Min(
        value = 1,
        message = "The capacity must be at least 1 guest."
    )
    @Max(
        value = 10,
        message = "The capacity cannot exceed 10 guests."
    )
    private Integer maxCapacity;

    @NotBlank(message = "Enter the main photo URL.")
    @Size(
        max = 500,
        message = "The photo URL cannot exceed 500 characters."
    )
    @Pattern(
        regexp = "(https?://\\S+)?",
        message = "Enter a photo URL that starts with http:// or https://."
    )
    private String mainPhoto;

    @Size(
        max = 10,
        message = "Add at most 10 additional photos."
    )
    private List<
        @Size(
            max = 500,
            message = "The photo URL cannot exceed 500 characters."
        )
        @Pattern(
            regexp = "(https?://\\S+)?",
            message = "Enter a photo URL that starts with http:// or https://."
        )
        String
    > secondaryPhotos = new ArrayList<>();

    public RoomType toRoomType() {
        RoomType entity = new RoomType();
        entity.setName(name);
        entity.setDescription(description);
        entity.setNightlyPrice(nightlyPrice);
        entity.setMaxCapacity(maxCapacity);
        entity.setMainPhoto(mainPhoto);
        entity.setSecondaryPhotos(secondaryPhotos);
        return entity;
    }
}
