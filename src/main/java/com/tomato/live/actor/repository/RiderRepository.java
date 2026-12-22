package com.tomato.live.actor.repository;

import com.tomato.live.actor.entity.Rider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RiderRepository
        extends JpaRepository<Rider, UUID> {

    Optional<Rider> findByUser_Id(UUID userId);

    boolean existsByUser_Id(UUID userId);
}