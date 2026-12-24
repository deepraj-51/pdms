package com.pdms.student.service;

import com.pdms.audit.service.AcademicAuditService;
import com.pdms.branch.entity.Branch;
import com.pdms.branch.repository.BranchRepository;
import com.pdms.common.exception.BadRequestException;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.student.dto.CreateStudentRequest;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StudentServiceTest {

    private final StudentRepository students = mock(StudentRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final StudentService service = new StudentService(
            students, mock(CurrentUserService.class), users, branches, mock(AcademicAuditService.class));
    private final CreateStudentRequest request = new CreateStudentRequest(
            4L, " Ab1 ", " Test Student ", " cse ", (short) 2027, new BigDecimal("8.65"), 0);

    private User existingUser(Role role) {
        User user = User.createInvitedUser("student@example.com", role);
        when(users.findById(4L)).thenReturn(Optional.of(user));
        return user;
    }

    private void assertRejected(Class<? extends RuntimeException> error) {
        assertThrows(error, () -> service.createStudent(request));
        verify(students, never()).save(any(Student.class));
    }

    @Test
    void createsUnverifiedProfileWithNormalizedValues() {
        User user = existingUser(Role.STUDENT);
        Branch branch = mock(Branch.class);
        when(branches.findByCode("CSE")).thenReturn(Optional.of(branch));
        when(students.save(any(Student.class))).thenAnswer(call -> call.getArgument(0));

        var response = service.createStudent(request);

        var captor = ArgumentCaptor.forClass(Student.class);
        verify(students).save(captor.capture());
        Student saved = captor.getValue();
        assertSame(user, saved.getUser());
        assertSame(branch, saved.getBranch());
        assertFalse(saved.isVerified());
        assertNull(saved.getVerifiedBy());
        assertNull(saved.getVerifiedAt());
        assertEquals("Ab1", response.rollNo());
        assertEquals("Test Student", response.fullName());
        assertEquals(request.cgpa(), response.cgpa());
        assertEquals(request.batchYear(), response.batchYear());
        assertEquals(request.backlogs(), response.backlogs());
    }

    @Test
    void rejectsMissingUser() {
        assertRejected(ResourceNotFoundException.class);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "STUDENT", mode = EnumSource.Mode.EXCLUDE)
    void rejectsNonStudentAccount(Role role) {
        existingUser(role);
        assertRejected(BadRequestException.class);
    }

    @Test
    void rejectsInactiveAccount() {
        User inactive = mock(User.class);
        when(inactive.getRole()).thenReturn(Role.STUDENT);
        when(inactive.isActive()).thenReturn(false);
        when(users.findById(4L)).thenReturn(Optional.of(inactive));
        assertRejected(ConflictException.class);
    }

    @Test
    void rejectsSecondProfileForSameUser() {
        existingUser(Role.STUDENT);
        when(students.existsByUser_Id(4L)).thenReturn(true);
        assertRejected(ConflictException.class);
    }

    @Test
    void checksTrimmedRollNumberForDuplicates() {
        existingUser(Role.STUDENT);
        when(students.existsByRollNo("Ab1")).thenReturn(true);
        assertRejected(ConflictException.class);
    }

    @Test
    void rejectsUnknownBranch() {
        existingUser(Role.STUDENT);
        assertRejected(ResourceNotFoundException.class);
        verify(branches).findByCode("CSE");
    }
}
