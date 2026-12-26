package com.xin.webhookrelay.repository;

import com.xin.webhookrelay.domain.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    boolean existsByKeyHash(String keyHash);
}