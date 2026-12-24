
package com.pdms.student.repository;

import com.pdms.student.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long>,
        JpaSpecificationExecutor<Student> {

    Optional<Student> findByUser_Id(Long userId);

    Optional<Student> findByRollNo(String rollNo);

    boolean existsByUser_Id(Long userId);

    boolean existsByRollNo(String rollNo);
}
