package com.surya.fooddelivery.restaurant;

import com.surya.fooddelivery.common.NotFoundException;
import com.surya.fooddelivery.restaurant.RestaurantDtos.*;
import com.surya.fooddelivery.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RestaurantService {

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;

    @Transactional
    public RestaurantResponse create(User owner, CreateRestaurantRequest request) {
        Restaurant restaurant = restaurantRepository.save(
                new Restaurant(request.name(), request.address(), owner));
        return RestaurantResponse.from(restaurant);
    }

    @Transactional(readOnly = true)
    public List<RestaurantResponse> listAll() {
        return restaurantRepository.findAll().stream().map(RestaurantResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<MenuItemResponse> getMenu(Long restaurantId) {
        getRestaurant(restaurantId); // 404 if the restaurant doesn't exist
        return menuItemRepository.findByRestaurantId(restaurantId).stream()
                .map(MenuItemResponse::from)
                .toList();
    }

    @Transactional
    public MenuItemResponse addMenuItem(User owner, Long restaurantId, CreateMenuItemRequest request) {
        Restaurant restaurant = getOwnedRestaurant(owner, restaurantId);
        MenuItem item = menuItemRepository.save(new MenuItem(request.name(), request.price(), restaurant));
        return MenuItemResponse.from(item);
    }

    // ---- helpers also used by OrderService ----

    public Restaurant getRestaurant(Long id) {
        return restaurantRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Restaurant " + id + " not found"));
    }

    /** Role check says "you are an owner"; this check says "you own THIS restaurant". */
    public Restaurant getOwnedRestaurant(User owner, Long restaurantId) {
        Restaurant restaurant = getRestaurant(restaurantId);
        if (!Objects.equals(restaurant.getOwner().getId(), owner.getId())) {
            throw new AccessDeniedException("You do not own this restaurant");
        }
        return restaurant;
    }
}
