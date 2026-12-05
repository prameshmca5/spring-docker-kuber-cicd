package com.example.commonservice;

import com.example.commonservice.api.CommonController;
import com.example.commonservice.domain.*;
import com.example.commonservice.infrastructure.persistence.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CommonControllerTest {

    @Mock private CountryRepository countryRepository;
    @Mock private CityRepository cityRepository;
    @Mock private AccountTypeRepository accountTypeRepository;
    @Mock private CustomerTypeRepository customerTypeRepository;
    @Mock private PaymentTypeRepository paymentTypeRepository;

    @InjectMocks
    private CommonController controller;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new com.example.platform.web.PlatformExceptionHandler()).build();
    }

    private static Country india() {
        Country c = new Country();
        c.setId(1L);
        c.setName("India");
        c.setCode("IN");
        return c;
    }

    @Test
    void listsCountries() throws Exception {
        when(countryRepository.findAll()).thenReturn(List.of(india()));
        mvc.perform(get("/api/common/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("IN"));
    }

    @Test
    void listsCitiesWithTheirCountry() throws Exception {
        City chennai = new City();
        chennai.setId(5L);
        chennai.setName("Chennai");
        chennai.setCountry(india());
        when(cityRepository.findAll()).thenReturn(List.of(chennai));

        mvc.perform(get("/api/common/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Chennai"))
                .andExpect(jsonPath("$[0].country.name").value("India"));
    }

    @Test
    void listsTheTypeTables() throws Exception {
        AccountType savings = new AccountType();
        savings.setId(1L);
        savings.setName("SAVINGS");
        CustomerType retail = new CustomerType();
        retail.setId(1L);
        retail.setName("RETAIL");
        PaymentType upi = new PaymentType();
        upi.setId(1L);
        upi.setName("UPI");
        when(accountTypeRepository.findAll()).thenReturn(List.of(savings));
        when(customerTypeRepository.findAll()).thenReturn(List.of(retail));
        when(paymentTypeRepository.findAll()).thenReturn(List.of(upi));

        mvc.perform(get("/api/common/account-types")).andExpect(jsonPath("$[0].name").value("SAVINGS"));
        mvc.perform(get("/api/common/customer-types")).andExpect(jsonPath("$[0].name").value("RETAIL"));
        mvc.perform(get("/api/common/payment-types")).andExpect(jsonPath("$[0].name").value("UPI"));
    }

    @Test
    void createsACountryWithoutTakingTheIdFromTheRequest() throws Exception {
        when(countryRepository.save(any(Country.class))).thenAnswer(inv -> {
            Country c = inv.getArgument(0);
            c.setId(10L);
            return c;
        });

        mvc.perform(post("/api/common/countries").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":1,\"name\":\"Japan\",\"code\":\"JP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.code").value("JP"));

        ArgumentCaptor<Country> saved = ArgumentCaptor.forClass(Country.class);
        verify(countryRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Japan");
    }

    @Test
    void aDuplicateCountryIsAConflictNotAServerError() throws Exception {
        when(countryRepository.existsByNameIgnoreCaseOrCodeIgnoreCase("India", "IN")).thenReturn(true);
        mvc.perform(post("/api/common/countries").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"India\",\"code\":\"IN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A country with this name or code already exists"));
        org.mockito.Mockito.verify(countryRepository, org.mockito.Mockito.never()).save(any());
    }
}
