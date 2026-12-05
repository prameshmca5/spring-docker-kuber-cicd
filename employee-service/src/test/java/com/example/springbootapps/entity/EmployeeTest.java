package com.example.springbootapps.entity;

import com.example.springbootapps.exception.DuplicateResourceException;
import com.example.springbootapps.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class EmployeeTest {

    @Test
    void builderSetsEveryField() {
        LocalDateTime created = LocalDateTime.of(2026, 1, 1, 9, 0);
        LocalDateTime updated = created.plusDays(1);

        Employee e = Employee.builder().id(1L).firstName("Jane").lastName("Doe").email("jane@example.com")
                .department("Ops").salary(10.0).phone("123").createdAt(created).updatedAt(updated).build();

        assertThat(e.getId()).isEqualTo(1L);
        assertThat(e.getFirstName()).isEqualTo("Jane");
        assertThat(e.getLastName()).isEqualTo("Doe");
        assertThat(e.getEmail()).isEqualTo("jane@example.com");
        assertThat(e.getDepartment()).isEqualTo("Ops");
        assertThat(e.getSalary()).isEqualTo(10.0);
        assertThat(e.getPhone()).isEqualTo("123");
        assertThat(e.getCreatedAt()).isEqualTo(created);
        assertThat(e.getUpdatedAt()).isEqualTo(updated);
    }

    @Test
    void settersUpdateTheTimestamps() {
        Employee e = new Employee();
        LocalDateTime now = LocalDateTime.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        assertThat(e.getCreatedAt()).isEqualTo(now);
        assertThat(e.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    void exceptionsKeepAPlainMessage() {
        assertThat(new ResourceNotFoundException("gone")).hasMessage("gone");
        assertThat(new DuplicateResourceException("twice")).hasMessage("twice");
    }
}
