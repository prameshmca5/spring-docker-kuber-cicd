package com.example.springbootapps.service;

import com.example.springbootapps.dto.EmployeeRequest;
import com.example.springbootapps.dto.EmployeeResponse;
import com.example.springbootapps.entity.Employee;
import com.example.springbootapps.exception.DuplicateResourceException;
import com.example.springbootapps.exception.ResourceNotFoundException;
import com.example.springbootapps.repository.EmployeeRepository;
import com.example.springbootapps.service.impl.EmployeeServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceImplTest {

    @Mock
    private EmployeeRepository repository;

    @InjectMocks
    private EmployeeServiceImpl service;

    private static final EmployeeRequest REQUEST =
            new EmployeeRequest("Jane", "Doe", "jane@example.com", "Engineering", 5000.0, "+1 555 0100");

    private static Employee jane() {
        return Employee.builder().id(1L).firstName("Jane").lastName("Doe").email("jane@example.com")
                .department("Engineering").salary(5000.0).phone("+1 555 0100").build();
    }

    @Test
    void createSavesAndMapsTheEmployee() {
        when(repository.existsByEmail("jane@example.com")).thenReturn(false);
        when(repository.save(any(Employee.class))).thenAnswer(inv -> {
            Employee e = inv.getArgument(0);
            e.setId(1L);
            return e;
        });

        EmployeeResponse response = service.createEmployee(REQUEST);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.firstName()).isEqualTo("Jane");
        assertThat(response.lastName()).isEqualTo("Doe");
        assertThat(response.email()).isEqualTo("jane@example.com");
        assertThat(response.department()).isEqualTo("Engineering");
        assertThat(response.salary()).isEqualTo(5000.0);
        assertThat(response.phone()).isEqualTo("+1 555 0100");
    }

    @Test
    void createRejectsADuplicateEmail() {
        when(repository.existsByEmail("jane@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.createEmployee(REQUEST))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Employee already exists with email: 'jane@example.com'");
        verify(repository, never()).save(any());
    }

    @Test
    void getByIdReturnsTheEmployee() {
        when(repository.findById(1L)).thenReturn(Optional.of(jane()));
        assertThat(service.getEmployeeById(1L).email()).isEqualTo("jane@example.com");
    }

    @Test
    void getByIdThrowsWhenMissing() {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getEmployeeById(9L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Employee not found with id: '9'");
    }

    @Test
    void getAllMapsEveryEmployee() {
        when(repository.findAll()).thenReturn(List.of(jane(), jane()));
        assertThat(service.getAllEmployees()).hasSize(2);
    }

    @Test
    void updateKeepingTheSameEmailSkipsTheDuplicateCheck() {
        when(repository.findById(1L)).thenReturn(Optional.of(jane()));
        when(repository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));
        EmployeeRequest update = new EmployeeRequest("Janet", "Roe", "JANE@example.com", "Ops", 6000.0, null);

        EmployeeResponse response = service.updateEmployee(1L, update);

        verify(repository, never()).existsByEmail(any());
        assertThat(response.firstName()).isEqualTo("Janet");
        assertThat(response.lastName()).isEqualTo("Roe");
        assertThat(response.department()).isEqualTo("Ops");
        assertThat(response.salary()).isEqualTo(6000.0);
        assertThat(response.phone()).isNull();
    }

    @Test
    void updateToAFreeEmailSucceeds() {
        when(repository.findById(1L)).thenReturn(Optional.of(jane()));
        when(repository.existsByEmail("new@example.com")).thenReturn(false);
        when(repository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));

        EmployeeRequest update = new EmployeeRequest("Jane", "Doe", "new@example.com", null, null, null);
        assertThat(service.updateEmployee(1L, update).email()).isEqualTo("new@example.com");
    }

    @Test
    void updateToATakenEmailIsRejected() {
        when(repository.findById(1L)).thenReturn(Optional.of(jane()));
        when(repository.existsByEmail("taken@example.com")).thenReturn(true);

        EmployeeRequest update = new EmployeeRequest("Jane", "Doe", "taken@example.com", null, null, null);
        assertThatThrownBy(() -> service.updateEmployee(1L, update))
                .isInstanceOf(DuplicateResourceException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void updateOfAMissingEmployeeThrows() {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateEmployee(9L, REQUEST))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteRemovesTheEmployee() {
        Employee jane = jane();
        when(repository.findById(1L)).thenReturn(Optional.of(jane));
        service.deleteEmployee(1L);
        verify(repository).delete(jane);
    }

    @Test
    void deleteOfAMissingEmployeeThrows() {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteEmployee(9L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).delete(any());
    }

    @Test
    void filtersByDepartment() {
        when(repository.findByDepartment("Engineering")).thenReturn(List.of(jane()));
        assertThat(service.getEmployeesByDepartment("Engineering"))
                .extracting(EmployeeResponse::department).containsExactly("Engineering");
    }

    @Test
    void searchesByKeyword() {
        when(repository.searchByKeyword("jan")).thenReturn(List.of(jane()));
        assertThat(service.searchEmployees("jan")).hasSize(1);
        ArgumentCaptor<String> keyword = ArgumentCaptor.forClass(String.class);
        verify(repository).searchByKeyword(keyword.capture());
        assertThat(keyword.getValue()).isEqualTo("jan");
    }
}
