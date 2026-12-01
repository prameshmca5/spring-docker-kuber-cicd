package com.example.commonservice.repository;

import com.example.commonservice.entity.Country;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CountryRepository extends JpaRepository<Country, Long> {
    boolean existsByNameIgnoreCaseOrCodeIgnoreCase(String name, String code);
}
