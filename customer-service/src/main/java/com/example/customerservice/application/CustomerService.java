package com.example.customerservice.application;

import com.example.customerservice.api.CustomerRequest;
import com.example.customerservice.domain.Customer;
import com.example.customerservice.infrastructure.persistence.CustomerRepository;
import com.example.platform.web.BankingException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/** Customer records (admins only; enforced by banking-platform admin-paths). Emails are unique. */
@Service
public class CustomerService {
    private final CustomerRepository customers;

    public CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    public List<Customer> list() {
        return customers.findAll().stream().sorted(Comparator.comparing(Customer::getId)).toList();
    }

    public Customer get(Long id) {
        return customers.findById(id).orElseThrow(() -> new BankingException.NotFound("Customer " + id + " not found"));
    }

    @Transactional
    public Customer create(CustomerRequest request) {
        if (customers.existsByEmailIgnoreCase(request.email().trim())) {
            throw new BankingException.Conflict("A customer with this email already exists");
        }
        Customer customer = new Customer();
        request.applyTo(customer);
        return customers.save(customer);
    }

    @Transactional
    public Customer update(Long id, CustomerRequest request) {
        Customer customer = get(id);
        if (!customer.getEmail().equalsIgnoreCase(request.email().trim()) && customers.existsByEmailIgnoreCase(request.email().trim())) {
            throw new BankingException.Conflict("A customer with this email already exists");
        }
        request.applyTo(customer);
        return customers.save(customer);
    }
}
