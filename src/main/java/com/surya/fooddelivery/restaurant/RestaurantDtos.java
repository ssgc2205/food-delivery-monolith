package com.surya.fooddelivery.restaurant;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

// We never return @Entity objects directly from controllers: DTOs control exactly what the client sees
// (e.g. we don't leak the owner's password hash) and avoid lazy-loading errors.
public final class RestaurantDtos {

    private RestaurantDtos() {
    }

    public record CreateRestaurantRequest(@NotBlank String name, @NotBlank String address) {
    }

    public record RestaurantResponse(Long id, String name, String address, String ownerName) {
        static RestaurantResponse from(Restaurant r) {
            return new RestaurantResponse(r.getId(), r.getName(), r.getAddress(), r.getOwner().getName());
        }
    }

    public record CreateMenuItemRequest(
            @NotBlank String name,
            @NotNull @DecimalMin(value = "0.01") BigDecimal price) {
    }

    public record MenuItemResponse(Long id, String name, BigDecimal price, boolean available) {
        static MenuItemResponse from(MenuItem m) {
            return new MenuItemResponse(m.getId(), m.getName(), m.getPrice(), m.isAvailable());
        }
    }
}
