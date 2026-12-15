package com.surya.fooddelivery.restaurant;

import com.surya.fooddelivery.restaurant.RestaurantDtos.*;
import com.surya.fooddelivery.user.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/restaurants")
@RequiredArgsConstructor
public class RestaurantController {

    private final RestaurantService restaurantService;

    // Public
    @GetMapping
    public List<RestaurantResponse> listAll() {
        return restaurantService.listAll();
    }

    // Public
    @GetMapping("/{id}/menu")
    public List<MenuItemResponse> getMenu(@PathVariable Long id) {
        return restaurantService.getMenu(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESTAURANT_OWNER')")
    public RestaurantResponse create(@AuthenticationPrincipal User owner,
                                     @Valid @RequestBody CreateRestaurantRequest request) {
        return restaurantService.create(owner, request);
    }

    @PostMapping("/{id}/menu")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESTAURANT_OWNER')")
    public MenuItemResponse addMenuItem(@AuthenticationPrincipal User owner,
                                        @PathVariable Long id,
                                        @Valid @RequestBody CreateMenuItemRequest request) {
        return restaurantService.addMenuItem(owner, id, request);
    }
}
