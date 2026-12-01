package com.example.commonservice.api;

import com.example.platform.web.BankingException;
import com.example.commonservice.domain.*;
import com.example.commonservice.infrastructure.persistence.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/common")
public class CommonController {

    @Autowired
    private CountryRepository countryRepository;

    @Autowired
    private CityRepository cityRepository;

    @Autowired
    private AccountTypeRepository accountTypeRepository;

    @Autowired
    private CustomerTypeRepository customerTypeRepository;

    @Autowired
    private PaymentTypeRepository paymentTypeRepository;

    @GetMapping("/countries")
    public List<Country> getAllCountries() {
        return countryRepository.findAll();
    }

    @GetMapping("/cities")
    public List<City> getAllCities() {
        return cityRepository.findAll();
    }

    @GetMapping("/account-types")
    public List<AccountType> getAllAccountTypes() {
        return accountTypeRepository.findAll();
    }

    @GetMapping("/customer-types")
    public List<CustomerType> getAllCustomerTypes() {
        return customerTypeRepository.findAll();
    }

    @GetMapping("/payment-types")
    public List<PaymentType> getAllPaymentTypes() {
        return paymentTypeRepository.findAll();
    }

    /**
     * Name and code are unique: a duplicate answers 409. It used to reach
     * the database and fail with a 500 (DataIntegrityViolationException),
     * which the central log check surfaced as ERROR lines.
     */
    @PostMapping("/countries")
    public ResponseEntity<?> createCountry(@RequestBody CreateCountryRequest request) {
        if (countryRepository.existsByNameIgnoreCaseOrCodeIgnoreCase(request.name(), request.code())) {
            throw new BankingException.Conflict("A country with this name or code already exists");
        }
        return ResponseEntity.ok(countryRepository.save(request.toEntity()));
    }
}
