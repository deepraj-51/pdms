package com.pdms.student.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.common.dto.PageResponse;
import com.pdms.student.dto.CreateStudentRequest;
import com.pdms.student.dto.StudentImportResponse;
import com.pdms.student.dto.StudentResponse;
import com.pdms.student.dto.AdminStudentResponse;
import com.pdms.student.dto.StudentSearchRequest;
import com.pdms.student.dto.UpdateStudentAcademicsRequest;
import com.pdms.student.service.StudentImportService;
import com.pdms.student.service.StudentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/students")
public class StudentController {

    private final StudentService studentService;
    private final StudentImportService studentImportService;

    public StudentController(StudentService studentService, StudentImportService studentImportService) {
        this.studentService = studentService;
        this.studentImportService = studentImportService;
    }

    @Operation(tags = "Student management", summary = "Create an unverified profile for a student account")
    @PostMapping
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<AdminStudentResponse> createStudent(
            @Valid @RequestBody CreateStudentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(studentService.createStudent(request));
    }

    @Operation(tags = "Student management", summary = "Import student profiles from CSV",
            description = "Each valid row commits independently. Inspect failedRows and errors even on HTTP 200.")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<StudentImportResponse> importStudents(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(studentImportService.importStudents(file));
    }

    @Operation(tags = "Student management", summary = "Search student profiles")
    @GetMapping
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<PageResponse<AdminStudentResponse>> getStudents(
            @Valid @ParameterObject @ModelAttribute StudentSearchRequest request) {

        return ResponseEntity.ok(studentService.getStudents(request));
    }

    @Operation(tags = "Student management", summary = "View a student by profile ID")
    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<AdminStudentResponse> getStudentById(@PathVariable Long id) {
        return ResponseEntity.ok(studentService.getStudentById(id));
    }

    @Operation(tags = "Student management", summary = "Update academic information",
            description = "A material academic change resets verification.")
    @PutMapping("/{id:\\d+}/academics")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<AdminStudentResponse> updateAcademics(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStudentAcademicsRequest request) {

        return ResponseEntity.ok(studentService.updateAcademics(id, request));
    }

    @Operation(tags = "Student management", summary = "Verify academic information",
            description = "Records the administrator and verification time.")
    @PutMapping("/{id:\\d+}/verification")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ResponseEntity<AdminStudentResponse> verifyStudent(@PathVariable Long id) {
        return ResponseEntity.ok(studentService.verifyStudent(id));
    }

    @Operation(tags = "Student management", summary = "View my student profile")
    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentResponse> getMyProfile() {

        return ResponseEntity.ok(
                studentService.getMyProfile()
        );
    }
}
