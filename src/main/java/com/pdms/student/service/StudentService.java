
package com.pdms.student.service;

import com.pdms.audit.dto.AcademicSnapshot;
import com.pdms.audit.service.AcademicAuditService;
import com.pdms.branch.entity.Branch;
import com.pdms.branch.repository.BranchRepository;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.BadRequestException;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.student.dto.CreateStudentRequest;
import com.pdms.student.dto.StudentResponse;
import com.pdms.student.dto.AdminStudentResponse;
import com.pdms.student.dto.StudentSearchRequest;
import com.pdms.student.dto.UpdateStudentAcademicsRequest;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import com.pdms.student.specification.StudentSpecification;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

@Service
public class StudentService {

    private final StudentRepository studentRepository;
    private final CurrentUserService currentUserService;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final AcademicAuditService academicAuditService;

    public StudentService(
            StudentRepository studentRepository,
            CurrentUserService currentUserService,
            UserRepository userRepository,
            BranchRepository branchRepository,
            AcademicAuditService academicAuditService) {

        this.studentRepository = studentRepository;
        this.currentUserService = currentUserService;
        this.userRepository = userRepository;
        this.branchRepository = branchRepository;
        this.academicAuditService = academicAuditService;
    }

    @Transactional
    public AdminStudentResponse createStudent(CreateStudentRequest request) {
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.getRole() != Role.STUDENT) {
            throw new BadRequestException("Selected user must have the STUDENT role");
        }
        if (!user.isActive()) {
            throw new ConflictException("Cannot create a profile for an inactive user");
        }
        if (studentRepository.existsByUser_Id(request.userId())) {
            throw new ConflictException("A student profile already exists for this user");
        }

        String rollNo = request.rollNo().trim();
        if (studentRepository.existsByRollNo(rollNo)) {
            throw new ConflictException("A student with this roll number already exists");
        }

        Branch branch = findBranch(request.branchCode());
        branch.requireActive();

        Student student = Student.createUnverified(
                user, rollNo, request.fullName(), branch,
                request.batchYear(), request.cgpa(), request.backlogs()
        );
        return AdminStudentResponse.from(studentRepository.save(student));
    }

    @Transactional
    public AdminStudentResponse updateAcademics(Long id, UpdateStudentAcademicsRequest request) {
        Student student = studentRepository.findForUpdateById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
        Branch branch = findBranch(request.branchCode());
        if (!branch.getId().equals(student.getBranch().getId())) {
            branch.requireActive();
        }
        AcademicSnapshot previous = AcademicSnapshot.capture(student);

        if (student.updateAcademics(branch, request.batchYear(), request.cgpa(), request.backlogs())) {
            academicAuditService.recordUpdate(previous, student);
        }
        return AdminStudentResponse.from(student);
    }

    @Transactional
    public AdminStudentResponse verifyStudent(Long id) {
        User admin = userRepository.findByEmailIgnoreCase(currentUserService.getCurrentUserEmail())
                .filter(user -> user.isActive() && user.getRole() == Role.TPO_ADMIN)
                .orElseThrow(() -> new AccessDeniedException("An active TPO administrator is required"));

        Student student = studentRepository.findForUpdateById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
        AcademicSnapshot previous = AcademicSnapshot.capture(student);

        // Match PostgreSQL timestamp precision in the response and audit history.
        if (student.verify(admin, Instant.now().truncatedTo(ChronoUnit.MICROS))) {
            academicAuditService.recordVerification(previous, student);
        }
        return AdminStudentResponse.from(student);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminStudentResponse> getStudents(StudentSearchRequest request) {
        Sort sort = Sort.by(Sort.Direction.fromString(request.direction()), request.sortBy());
        if (!"id".equals(request.sortBy())) {
            // Keep ties in a consistent order across page boundaries.
            sort = sort.and(Sort.by("id"));
        }

        Pageable pageable = PageRequest.of(request.page(), request.size(), sort);
        Page<Student> students = studentRepository.findAll(StudentSpecification.from(request), pageable);
        return PageResponse.from(students.map(AdminStudentResponse::from));
    }

    @Transactional(readOnly = true)
    public AdminStudentResponse getStudentById(Long id) {
        Student student = studentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));

        return AdminStudentResponse.from(student);
    }

    @Transactional(readOnly = true)
    public StudentResponse getMyProfile() {

        Long userId = currentUserService.getCurrentUserId();

        Student student = studentRepository.findByUser_Id(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Student profile not found"
                        )
                );

        return mapToResponse(student);
    }

    private Branch findBranch(String code) {
        return branchRepository.findByCode(code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
    }

    private StudentResponse mapToResponse(Student student) {

        return new StudentResponse(
                student.getId(),
                student.getRollNo(),
                student.getFullName(),
                student.getBranch().getCode(),
                student.getBranch().getName(),
                student.getBatchYear(),
                student.getCgpa(),
                student.getBacklogs(),
                student.isVerified(),
                student.getVerifiedAt()
        );
    }
}
