package com.session19_bai5.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class EmployeeController {

    @GetMapping("/employees/salary")
    @PreAuthorize("hasRole('ADMIN') or hasRole('EMPLOYEE')")
    public ResponseEntity<?> getSalaryInfo(Authentication authentication) {
        Map<String, Object> response = new HashMap<>();
        response.put("username", authentication.getName());
        response.put("salary", "25,000,000 VND");
        response.put("month", "06/2026");
        response.put("message", "Thông tin lương của bạn.");
        return ResponseEntity.ok(response);
    }

    @GetMapping("/employees/contract")
    @PreAuthorize("hasRole('ADMIN') or hasRole('EMPLOYEE')")
    public ResponseEntity<?> getContractInfo(Authentication authentication) {
        Map<String, Object> response = new HashMap<>();
        response.put("username", authentication.getName());
        response.put("contractType", "Toàn thời gian");
        response.put("startDate", "01/01/2024");
        response.put("endDate", "31/12/2026");
        response.put("message", "Thông tin hợp đồng của bạn.");
        return ResponseEntity.ok(response);
    }

    @GetMapping("/admin/employees")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getAllEmployees() {
        Map<String, Object> response = new HashMap<>();
        response.put("totalEmployees", 150);
        response.put("message", "Danh sách nhân viên (chỉ Admin mới xem được).");
        return ResponseEntity.ok(response);
    }
}
