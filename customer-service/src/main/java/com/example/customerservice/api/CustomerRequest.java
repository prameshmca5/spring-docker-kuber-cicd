package com.example.customerservice.api;

import com.example.customerservice.domain.Customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST and PUT /api/v1/customers (id and createdAt are never taken from it). */
public record CustomerRequest(
        @NotBlank(message = "First name is required") @Size(max = 50, message = "First name is too long") String firstName,
        @NotBlank(message = "Last name is required") @Size(max = 50, message = "Last name is too long") String lastName,
        @NotBlank(message = "Email is required") @Email(message = "Email must be valid") String email,
        @Pattern(regexp = "^$|^[+]?[0-9\\- ]{7,20}$", message = "Phone number is invalid") String phone,
        @Size(max = 60, message = "City is too long") String city) {

    public void applyTo(Customer c) {
        c.setFirstName(firstName.trim());
        c.setLastName(lastName.trim());
        c.setEmail(email.trim());
        c.setPhone(phone);
        c.setCity(city);
    }
}
