package com.example.paymentservice.infrastructure.persistence;

import com.example.paymentservice.domain.Payment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** The customer's payments, including rows from before payments had an owner (matched by account). */
    @Query("select p from Payment p where p.customerId = :customer or (p.customerId is null and p.accountId in :accounts)"
            + " order by p.id desc")
    List<Payment> mine(Long customer, Collection<Long> accounts);

    /** Saga work: due scheduled payments, plus sagas in flight (debited, or waiting for their refund). */
    @Query("select p from Payment p where (p.status = 'SCHEDULED' and (p.dueDate is null or p.dueDate <= :today))"
            + " or p.status in ('DEBITED', 'REFUND_PENDING') order by p.id")
    List<Payment> work(LocalDate today, Pageable page);
}
