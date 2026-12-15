package com.surya.fooddelivery.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Spring Data writes the SQL for us based on the method name.
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
