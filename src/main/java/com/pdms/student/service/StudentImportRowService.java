package com.pdms.student.service;

import com.pdms.branch.repository.BranchRepository;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.student.dto.StudentCsvRow;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class StudentImportRowService {
    private final UserRepository users;
    private final StudentRepository students;
    private final BranchRepository branches;

    public StudentImportRowService(UserRepository users, StudentRepository students, BranchRepository branches) {
        this.users = users;
        this.students = students;
        this.branches = branches;
    }

    /** Import one validated row. Let failures reach the caller after rollback. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void importRow(StudentCsvRow row) {
        var branch = branches.findByCode(row.branchCode().trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        branch.requireActive();

        User account = users.save(User.createInvitedUser(row.email(), Role.STUDENT));
        students.save(Student.createUnverified(account, row.rollNo(), row.fullName(), branch,
                row.batchYear(), row.cgpa(), row.backlogs()));
    }
}
