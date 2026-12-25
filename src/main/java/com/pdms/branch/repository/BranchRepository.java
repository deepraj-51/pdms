package com.pdms.branch.repository;

import com.pdms.branch.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.Set;

public interface BranchRepository extends JpaRepository<Branch, Long> {

    Optional<Branch> findByCode(String code);

    Set<Branch> findByCodeIn(Set<String> codes);
}
