package com.surya.fooddelivery.order;

import com.surya.fooddelivery.common.BadRequestException;
import com.surya.fooddelivery.common.NotFoundException;
import com.surya.fooddelivery.order.OrderDtos.*;
import com.surya.fooddelivery.restaurant.MenuItem;
import com.surya.fooddelivery.restaurant.MenuItemRepository;
import com.surya.fooddelivery.restaurant.Restaurant;
import com.surya.fooddelivery.restaurant.RestaurantService;
import com.surya.fooddelivery.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final MenuItemRepository menuItemRepository;
    // In a monolith, "talking to the restaurant module" is just a method call, not an HTTP call.
    private final RestaurantService restaurantService;

    /**
     * @Transactional: everything here succeeds together or fails together.
     * If item 3 of 3 is invalid, items 1 and 2 are not saved either.
     */
    @Transactional
    public OrderResponse placeOrder(User customer, PlaceOrderRequest request) {
        Restaurant restaurant = restaurantService.getRestaurant(request.restaurantId());
        Order order = new Order(customer, restaurant);

        for (ItemRequest itemRequest : request.items()) {
            MenuItem menuItem = menuItemRepository.findById(itemRequest.menuItemId())
                    .orElseThrow(() -> new NotFoundException("Menu item " + itemRequest.menuItemId() + " not found"));

            if (!Objects.equals(menuItem.getRestaurant().getId(), restaurant.getId())) {
                throw new BadRequestException("Menu item " + menuItem.getId() + " is not from this restaurant");
            }
            if (!menuItem.isAvailable()) {
                throw new BadRequestException(menuItem.getName() + " is not available right now");
            }
            order.addItem(new OrderItem(menuItem, itemRequest.quantity()));
        }

        // Payment would go here in a real app (e.g. call a payment gateway before saving).
        return OrderResponse.from(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(User customer) {
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId()).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getRestaurantOrders(User owner, Long restaurantId) {
        restaurantService.getOwnedRestaurant(owner, restaurantId); // must own it to see its orders
        return orderRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId).stream()
                .map(OrderResponse::from)
                .toList();
    }

    /** Restaurant owner moves the order forward: ACCEPTED, PREPARING, OUT_FOR_DELIVERY, DELIVERED. */
    @Transactional
    public OrderResponse updateStatus(User owner, Long orderId, OrderStatus newStatus) {
        Order order = getOrder(orderId);
        restaurantService.getOwnedRestaurant(owner, order.getRestaurant().getId());
        changeStatus(order, newStatus);
        return OrderResponse.from(order); // no save() needed: JPA saves changes to managed entities on commit
    }

    /** Customer can cancel only their own order, and only before the restaurant accepts it. */
    @Transactional
    public OrderResponse cancel(User customer, Long orderId) {
        Order order = getOrder(orderId);
        if (!Objects.equals(order.getCustomer().getId(), customer.getId())) {
            throw new AccessDeniedException("This is not your order");
        }
        if (order.getStatus() != OrderStatus.PLACED) {
            throw new BadRequestException("Order can only be cancelled before the restaurant accepts it");
        }
        changeStatus(order, OrderStatus.CANCELLED);
        return OrderResponse.from(order);
    }

    private void changeStatus(Order order, OrderStatus newStatus) {
        if (!order.getStatus().canMoveTo(newStatus)) {
            throw new BadRequestException("Cannot move order from " + order.getStatus() + " to " + newStatus);
        }
        order.setStatus(newStatus);
    }

    private Order getOrder(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new NotFoundException("Order " + orderId + " not found"));
    }
}
