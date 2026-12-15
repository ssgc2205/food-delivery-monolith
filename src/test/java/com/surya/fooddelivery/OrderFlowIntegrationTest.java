package com.surya.fooddelivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Walks through the whole app like a real user would:
 * owner creates restaurant + menu -> customer orders -> owner moves order through statuses.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderFlowIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    void fullOrderFlow() throws Exception {
        String ownerToken = register("Owner", "owner1@test.com", "RESTAURANT_OWNER");
        String customerToken = register("Customer", "cust1@test.com", "CUSTOMER");

        // Owner creates a restaurant and two menu items
        long restaurantId = call(post("/api/restaurants"), ownerToken,
                "{\"name\":\"Biryani House\",\"address\":\"Hyderabad\"}", 201).get("id").asLong();
        long biryaniId = call(post("/api/restaurants/" + restaurantId + "/menu"), ownerToken,
                "{\"name\":\"Chicken Biryani\",\"price\":250.00}", 201).get("id").asLong();
        long cokeId = call(post("/api/restaurants/" + restaurantId + "/menu"), ownerToken,
                "{\"name\":\"Coke\",\"price\":40.50}", 201).get("id").asLong();

        // Anyone can see the menu without logging in
        mvc.perform(get("/api/restaurants/" + restaurantId + "/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Customer places an order: 2 x 250 + 1 x 40.50 = 540.50
        String orderBody = """
                {"restaurantId": %d, "items": [
                    {"menuItemId": %d, "quantity": 2},
                    {"menuItemId": %d, "quantity": 1}
                ]}""".formatted(restaurantId, biryaniId, cokeId);
        JsonNode order = call(post("/api/orders"), customerToken, orderBody, 201);
        long orderId = order.get("id").asLong();
        assertThat(order.get("totalAmount").decimalValue()).isEqualByComparingTo("540.50");
        assertThat(order.get("status").asText()).isEqualTo("PLACED");

        // Owner sees it in the restaurant's orders
        mvc.perform(withToken(get("/api/orders/restaurant/" + restaurantId), ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));

        // Illegal jump PLACED -> DELIVERED is rejected
        call(patch("/api/orders/" + orderId + "/status"), ownerToken, "{\"status\":\"DELIVERED\"}", 400);

        // Owner accepts; now the customer can no longer cancel
        call(patch("/api/orders/" + orderId + "/status"), ownerToken, "{\"status\":\"ACCEPTED\"}", 200);
        call(post("/api/orders/" + orderId + "/cancel"), customerToken, null, 400);

        // Walk to DELIVERED
        call(patch("/api/orders/" + orderId + "/status"), ownerToken, "{\"status\":\"PREPARING\"}", 200);
        call(patch("/api/orders/" + orderId + "/status"), ownerToken, "{\"status\":\"OUT_FOR_DELIVERY\"}", 200);
        JsonNode delivered = call(patch("/api/orders/" + orderId + "/status"), ownerToken,
                "{\"status\":\"DELIVERED\"}", 200);
        assertThat(delivered.get("status").asText()).isEqualTo("DELIVERED");

        // Customer's order history shows it
        mvc.perform(withToken(get("/api/orders/my"), customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("DELIVERED"));
    }

    @Test
    void customerCanCancelBeforeAcceptance() throws Exception {
        String ownerToken = register("Owner2", "owner2@test.com", "RESTAURANT_OWNER");
        String customerToken = register("Customer2", "cust2@test.com", "CUSTOMER");
        long restaurantId = call(post("/api/restaurants"), ownerToken,
                "{\"name\":\"Pizza Place\",\"address\":\"Bangalore\"}", 201).get("id").asLong();
        long pizzaId = call(post("/api/restaurants/" + restaurantId + "/menu"), ownerToken,
                "{\"name\":\"Margherita\",\"price\":300}", 201).get("id").asLong();

        long orderId = call(post("/api/orders"), customerToken,
                "{\"restaurantId\":%d,\"items\":[{\"menuItemId\":%d,\"quantity\":1}]}".formatted(restaurantId, pizzaId),
                201).get("id").asLong();

        JsonNode cancelled = call(post("/api/orders/" + orderId + "/cancel"), customerToken, null, 200);
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
    }

    @Test
    void securityRules() throws Exception {
        String customerToken = register("Customer3", "cust3@test.com", "CUSTOMER");
        String otherOwnerToken = register("Owner3", "owner3@test.com", "RESTAURANT_OWNER");

        // No token -> 401
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        // Customer trying to create a restaurant -> 403 (wrong role)
        call(post("/api/restaurants"), customerToken, "{\"name\":\"X\",\"address\":\"Y\"}", 403);

        // Owner adding a menu item to a restaurant they don't own (seeded restaurant id 1) -> 403
        call(post("/api/restaurants/1/menu"), otherOwnerToken, "{\"name\":\"Hack\",\"price\":1}", 403);

        // Wrong password -> 400
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cust3@test.com\",\"password\":\"wrongpass\"}"))
                .andExpect(status().isBadRequest());

        // Validation: empty items list -> 400
        call(post("/api/orders"), customerToken, "{\"restaurantId\":1,\"items\":[]}", 400);
    }

    // ---------- helpers ----------

    private String register(String name, String email, String role) throws Exception {
        String body = """
                {"name":"%s","email":"%s","password":"secret123","role":"%s"}""".formatted(name, email, role);
        String response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("token").asText();
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token);
    }

    private JsonNode call(MockHttpServletRequestBuilder req, String token, String body, int expectedStatus) throws Exception {
        req = withToken(req, token);
        if (body != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mvc.perform(req)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return response.isBlank() ? null : json.readTree(response);
    }
}
