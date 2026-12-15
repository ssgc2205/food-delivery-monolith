package com.surya.fooddelivery.order;

import com.surya.fooddelivery.order.OrderDtos.*;
import com.surya.fooddelivery.user.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderResponse placeOrder(@AuthenticationPrincipal User customer,
                                    @Valid @RequestBody PlaceOrderRequest request) {
        return orderService.placeOrder(customer, request);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<OrderResponse> myOrders(@AuthenticationPrincipal User customer) {
        return orderService.getMyOrders(customer);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderResponse cancel(@AuthenticationPrincipal User customer, @PathVariable Long id) {
        return orderService.cancel(customer, id);
    }

    @GetMapping("/restaurant/{restaurantId}")
    @PreAuthorize("hasRole('RESTAURANT_OWNER')")
    public List<OrderResponse> restaurantOrders(@AuthenticationPrincipal User owner,
                                                @PathVariable Long restaurantId) {
        return orderService.getRestaurantOrders(owner, restaurantId);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('RESTAURANT_OWNER')")
    public OrderResponse updateStatus(@AuthenticationPrincipal User owner,
                                      @PathVariable Long id,
                                      @Valid @RequestBody UpdateStatusRequest request) {
        return orderService.updateStatus(owner, id, request.status());
    }
}
