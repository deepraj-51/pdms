
package com.pdms.student.repository;

import com.pdms.student.entity.Student;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long>,
        JpaSpecificationExecutor<Student> {

    @Override
    @EntityGraph(attributePaths = {"branch", "user"})
    Page<Student> findAll(Specification<Student> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"branch", "user"})
    Optional<Student> findById(Long id);

    // Serialize edits so the audit snapshot reflects the last committed values.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Student> findForUpdateById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Student> findForUpdateByUser_Id(Long userId);

    Optional<Student> findByUser_Id(Long userId);

    Optional<Student> findByRollNo(String rollNo);

    boolean existsByUser_Id(Long userId);

    boolean existsByRollNo(String rollNo);
}
