
package com.pdms.student.service;

import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.student.dto.StudentResponse;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {

    private final StudentRepository studentRepository;
    private final CurrentUserService currentUserService;

    public StudentService(
            StudentRepository studentRepository,
            CurrentUserService currentUserService) {

        this.studentRepository = studentRepository;
        this.currentUserService = currentUserService;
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
