package com.surya.fooddelivery.common;

import com.surya.fooddelivery.restaurant.MenuItem;
import com.surya.fooddelivery.restaurant.MenuItemRepository;
import com.surya.fooddelivery.restaurant.Restaurant;
import com.surya.fooddelivery.restaurant.RestaurantRepository;
import com.surya.fooddelivery.user.Role;
import com.surya.fooddelivery.user.User;
import com.surya.fooddelivery.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Fills the empty in-memory DB with a demo owner, customer, restaurant and menu on startup,
 * so you can try the APIs immediately. Both demo users have password "password123".
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }
        String password = passwordEncoder.encode("password123");
        User owner = userRepository.save(new User("Ravi (Owner)", "owner@demo.com", password, Role.RESTAURANT_OWNER));
        userRepository.save(new User("Surya (Customer)", "customer@demo.com", password, Role.CUSTOMER));

        Restaurant restaurant = restaurantRepository.save(new Restaurant("Chennai Dosa Corner", "Adyar, Chennai", owner));
        menuItemRepository.save(new MenuItem("Masala Dosa", new BigDecimal("90.00"), restaurant));
        menuItemRepository.save(new MenuItem("Idli (2 pcs)", new BigDecimal("50.00"), restaurant));
        menuItemRepository.save(new MenuItem("Filter Coffee", new BigDecimal("30.00"), restaurant));
    }
}
