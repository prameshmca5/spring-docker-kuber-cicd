package com.example.customerservice;

import com.example.customerservice.api.CustomerController;
import com.example.customerservice.application.CustomerService;
import com.example.customerservice.domain.Customer;
import com.example.customerservice.infrastructure.persistence.CustomerRepository;
import com.example.platform.web.PlatformExceptionHandler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CustomerControllerTest {

    @Mock private CustomerRepository repository;
    private MockMvc mvc;

    private static final String JANE = """
            {"id":99,"firstName":" Jane ","lastName":"Doe","email":"jane@example.com","phone":"+91 98400 12345","city":"Chennai"}""";

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new CustomerController(new CustomerService(repository)))
                .setControllerAdvice(new PlatformExceptionHandler()).build();
    }

    private static Customer customer(long id, String email) {
        Customer c = new Customer();
        c.setId(id);
        c.setFirstName("Jane");
        c.setLastName("Doe");
        c.setEmail(email);
        return c;
    }

    @Test
    void listsCustomersById() throws Exception {
        when(repository.findAll()).thenReturn(List.of(customer(2, "b@x.io"), customer(1, "a@x.io")));
        mvc.perform(get("/api/v1/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(1));
    }

    @Test
    void getsOneCustomerOr404() throws Exception {
        when(repository.findById(1L)).thenReturn(Optional.of(customer(1, "a@x.io")));
        when(repository.findById(9L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/customers/1")).andExpect(jsonPath("$.email").value("a@x.io"));
        mvc.perform(get("/api/v1/customers/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Customer 9 not found"));
    }

    @Test
    void createsACustomerIgnoringAnyIdInTheBody() throws Exception {
        when(repository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(false);
        when(repository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(5L);
            return c;
        });

        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content(JANE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.city").value("Chennai"))
                .andExpect(jsonPath("$.phone").value("+91 98400 12345"));
    }

    @Test
    void rejectsADuplicateEmail() throws Exception {
        when(repository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(true);
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content(JANE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A customer with this email already exists"));
        verify(repository, never()).save(any());
    }

    @Test
    void validatesTheBody() throws Exception {
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"\",\"lastName\":\"Doe\",\"email\":\"nope\",\"phone\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email must be valid; First name is required; Phone number is invalid"));
    }

    @Test
    void updatesKeepingTheSameEmail() throws Exception {
        when(repository.findById(1L)).thenReturn(Optional.of(customer(1, "JANE@example.com")));
        when(repository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        mvc.perform(put("/api/v1/customers/1").contentType(MediaType.APPLICATION_JSON).content(JANE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("jane@example.com"));
        verify(repository, never()).existsByEmailIgnoreCase(any());
    }

    @Test
    void updatingToAnotherCustomersEmailIsRejected() throws Exception {
        when(repository.findById(1L)).thenReturn(Optional.of(customer(1, "old@example.com")));
        when(repository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(true);
        mvc.perform(put("/api/v1/customers/1").contentType(MediaType.APPLICATION_JSON).content(JANE))
                .andExpect(status().isConflict());
    }

    @Test
    void updatingToAFreeEmailWorks() throws Exception {
        when(repository.findById(1L)).thenReturn(Optional.of(customer(1, "old@example.com")));
        when(repository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(false);
        when(repository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        mvc.perform(put("/api/v1/customers/1").contentType(MediaType.APPLICATION_JSON).content(JANE))
                .andExpect(status().isOk());
    }
}
