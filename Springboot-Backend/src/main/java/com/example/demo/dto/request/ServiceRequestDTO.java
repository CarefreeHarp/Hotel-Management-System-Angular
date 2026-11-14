package com.example.demo.dto.request;

import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ActivationStatus;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/**
 * Recibe los datos editables de un servicio del hotel y sus imágenes.
 * El servicio comprueba el nombre de URL y las restricciones de activación antes de guardar.
 */
@Data
public class ServiceRequestDTO {
    @NotBlank(message = "Enter the service name.")
    @Size(
        max = 100,
        message = "The name cannot exceed 100 characters."
    )
    private String name;

    @NotBlank(message = "The service needs a URL name.")
    @Size(
        max = 100,
        message = "The URL name cannot exceed 100 characters."
    )
    private String urlName;

    @NotBlank(message = "Enter a description.")
    @Size(
        max = 5000,
        message = "The description cannot exceed 5,000 characters."
    )
    private String description;

    @NotNull(message = "Enter the price.")
    @PositiveOrZero(message = "The price cannot be negative.")
    @Digits(
        integer = 8,
        fraction = 2,
        message = "Enter a price of up to 99,999,999.99 with at most two decimals."
    )
    private BigDecimal price;

    @NotBlank(message = "Enter the category.")
    @Size(
        max = 50,
        message = "The category cannot exceed 50 characters."
    )
    private String category;

    @NotNull(message = "Select the activation status.")
    private ActivationStatus activationStatus = ActivationStatus.ACTIVE;

    @Size(
        max = 255,
        message = "The summary cannot exceed 255 characters."
    )
    private String summary;

    @Size(
        max = 50,
        message = "The duration cannot exceed 50 characters."
    )
    private String duration;

    @Size(
        max = 100,
        message = "The schedule cannot exceed 100 characters."
    )
    private String availability;

    @Size(
        max = 100,
        message = "The location cannot exceed 100 characters."
    )
    private String location;

    @NotBlank(message = "Enter the main photo URL.")
    @Size(
        max = 500,
        message = "The photo URL cannot exceed 500 characters."
    )
    @Pattern(
        regexp = "(https?://\\S+)?",
        message = "Enter a photo URL that starts with http:// or https://."
    )
    private String mainImageUrl;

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
    > secondaryImageUrls = new ArrayList<>();

    public Service toService() {
        Service entity = new Service();
        entity.setName(name);
        entity.setUrlName(urlName);
        entity.setDescription(description);
        entity.setPrice(price);
        entity.setCategory(category);
        entity.setActivationStatus(activationStatus);
        entity.setSummary(summary);
        entity.setDuration(duration);
        entity.setAvailability(availability);
        entity.setLocation(location);
        entity.setMainImageUrl(mainImageUrl);
        entity.setSecondaryImageUrls(secondaryImageUrls);
        return entity;
    }
}
