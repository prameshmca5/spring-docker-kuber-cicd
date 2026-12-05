package com.example.paymentservice.infrastructure.persistence;

import com.example.paymentservice.domain.SagaStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SagaStepRepository extends JpaRepository<SagaStep, Long> {
    List<SagaStep> findByPaymentIdOrderByIdAsc(Long paymentId);
}
