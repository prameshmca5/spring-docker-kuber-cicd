package com.example.springbootapps.controller;

import com.example.springbootapps.dto.EmployeeRequest;
import com.example.springbootapps.dto.EmployeeResponse;
import com.example.springbootapps.exception.DuplicateResourceException;
import com.example.springbootapps.exception.GlobalExceptionHandler;
import com.example.springbootapps.exception.ResourceNotFoundException;
import com.example.springbootapps.service.EmployeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EmployeeControllerTest {

    @Mock
    private EmployeeService service;

    @InjectMocks
    private EmployeeController controller;

    private MockMvc mvc;

    private static final EmployeeResponse JANE = new EmployeeResponse(1L, "Jane", "Doe", "jane@example.com",
            "Engineering", 5000.0, "+1 555 0100", LocalDateTime.now(), LocalDateTime.now());

    private static final String VALID_BODY = """
            {"firstName":"Jane","lastName":"Doe","email":"jane@example.com",
             "department":"Engineering","salary":5000,"phone":"+1 555 0100"}""";

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createReturns201() throws Exception {
        when(service.createEmployee(any(EmployeeRequest.class))).thenReturn(JANE);

        mvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Employee created successfully"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void createWithInvalidFieldsReturns400WithEveryMessage() throws Exception {
        String body = """
                {"firstName":"J","lastName":"","email":"not-an-email","salary":-1,"phone":"abc"}""";

        mvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors", hasItems(
                        "First name must be between 2 and 50 characters",
                        "Email must be a valid email address",
                        "Salary must be greater than 0",
                        "Phone number is invalid")));
        verifyNoInteractions(service);
    }

    @Test
    void createWithADuplicateEmailReturns409() throws Exception {
        when(service.createEmployee(any())).thenThrow(new DuplicateResourceException("Employee", "email", "jane@example.com"));

        mvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Employee already exists with email: 'jane@example.com'"));
    }

    @Test
    void getByIdReturnsTheEmployee() throws Exception {
        when(service.getEmployeeById(1L)).thenReturn(JANE);

        mvc.perform(get("/api/v1/employees/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("jane@example.com"));
    }

    @Test
    void getByIdOfAMissingEmployeeReturns404() throws Exception {
        when(service.getEmployeeById(9L)).thenThrow(new ResourceNotFoundException("Employee", "id", 9L));

        mvc.perform(get("/api/v1/employees/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Employee not found with id: '9'"));
    }

    @Test
    void listWithoutFiltersReturnsEveryone() throws Exception {
        when(service.getAllEmployees()).thenReturn(List.of(JANE));

        mvc.perform(get("/api/v1/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));
        verify(service).getAllEmployees();
    }

    @Test
    void blankFiltersAreIgnored() throws Exception {
        when(service.getAllEmployees()).thenReturn(List.of());

        mvc.perform(get("/api/v1/employees").param("keyword", " ").param("department", ""))
                .andExpect(status().isOk());
        verify(service).getAllEmployees();
        verify(service, never()).searchEmployees(any());
    }

    @Test
    void keywordSearchesEmployees() throws Exception {
        when(service.searchEmployees("jan")).thenReturn(List.of(JANE));

        mvc.perform(get("/api/v1/employees").param("keyword", "jan").param("department", "Ops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].firstName").value("Jane"));
        verify(service, never()).getEmployeesByDepartment(any());
    }

    @Test
    void departmentFiltersEmployees() throws Exception {
        when(service.getEmployeesByDepartment("Engineering")).thenReturn(List.of(JANE));

        mvc.perform(get("/api/v1/employees").param("department", "Engineering"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].department").value("Engineering"));
    }

    @Test
    void updateReturnsTheUpdatedEmployee() throws Exception {
        when(service.updateEmployee(eq(1L), any(EmployeeRequest.class))).thenReturn(JANE);

        mvc.perform(put("/api/v1/employees/1").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Employee updated successfully"));
    }

    @Test
    void deleteReturnsOk() throws Exception {
        mvc.perform(delete("/api/v1/employees/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Employee deleted successfully"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(service).deleteEmployee(1L);
    }

    @Test
    void unexpectedErrorsReturn500() throws Exception {
        when(service.getEmployeeById(1L)).thenThrow(new IllegalStateException("database down"));

        mvc.perform(get("/api/v1/employees/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred: database down"));
    }
}
