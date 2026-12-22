package com.tomato.live.actor.repository;

import com.tomato.live.actor.entity.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RestaurantRepository
        extends JpaRepository<Restaurant, UUID> {

    Optional<Restaurant> findByUser_Id(UUID userId);

    boolean existsByUser_Id(UUID userId);
}