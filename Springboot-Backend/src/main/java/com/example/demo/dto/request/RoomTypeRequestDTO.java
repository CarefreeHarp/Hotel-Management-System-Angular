package com.example.demo.dto.request;

import com.example.demo.entities.RoomType;
import jakarta.validation.constraints.Digits;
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
 * El servicio conserva los datos físicos del plano y normaliza las direcciones recibidas.
 */
@Data
public class RoomTypeRequestDTO {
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
        entity.setDescription(description);
        entity.setNightlyPrice(nightlyPrice);
        entity.setMainPhoto(mainPhoto);
        entity.setSecondaryPhotos(secondaryPhotos);
        return entity;
    }
}
