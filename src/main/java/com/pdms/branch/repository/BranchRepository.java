package com.pdms.branch.repository;

import com.pdms.branch.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.List;

import java.util.Optional;
import java.util.Set;

public interface BranchRepository extends JpaRepository<Branch, Long>, JpaSpecificationExecutor<Branch> {

    boolean existsByCode(String code);
    List<Branch> findByActiveTrueOrderByNameAscCodeAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Branch> findForUpdateById(Long id);

    // Hold the status stable until the assignment transaction commits.
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Branch> findByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Set<Branch> findByCodeIn(Set<String> codes);
}
