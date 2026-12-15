package com.surya.fooddelivery.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    // Client only sends IDs and quantities. Prices are always read from the DB,
    // never trusted from the client.
    public record PlaceOrderRequest(
            @NotNull Long restaurantId,
            @NotEmpty List<@Valid ItemRequest> items) {
    }

    public record ItemRequest(@NotNull Long menuItemId, @Min(1) int quantity) {
    }

    public record UpdateStatusRequest(@NotNull OrderStatus status) {
    }

    public record OrderItemResponse(String itemName, BigDecimal unitPrice, int quantity) {
    }

    public record OrderResponse(
            Long id,
            Long restaurantId,
            String restaurantName,
            String customerName,
            OrderStatus status,
            BigDecimal totalAmount,
            Instant createdAt,
            List<OrderItemResponse> items) {

        static OrderResponse from(Order o) {
            List<OrderItemResponse> items = o.getItems().stream()
                    .map(i -> new OrderItemResponse(i.getItemName(), i.getUnitPrice(), i.getQuantity()))
                    .toList();
            return new OrderResponse(
                    o.getId(),
                    o.getRestaurant().getId(),
                    o.getRestaurant().getName(),
                    o.getCustomer().getName(),
                    o.getStatus(),
                    o.getTotalAmount(),
                    o.getCreatedAt(),
                    items);
        }
    }
}
