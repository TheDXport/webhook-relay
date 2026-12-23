package com.xin.webhookrelay.repository;

import com.xin.webhookrelay.domain.Endpoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EndpointRepository extends JpaRepository<Endpoint, Long> {

    // Spring writes the SQL from the method name:
    // SELECT * FROM endpoints WHERE token = ? AND active = true
    Optional<Endpoint> findByTokenAndActiveTrue(String token);
}