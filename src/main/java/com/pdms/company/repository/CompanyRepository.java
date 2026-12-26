package com.pdms.company.repository;

import com.pdms.company.entity.Company;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    @Query(value = "SELECT id FROM companies WHERE lower(btrim(name)) = lower(btrim(:name))", nativeQuery = true)
    Optional<Long> findIdByNormalizedName(@Param("name") String name);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Company> findForUpdateById(Long id);

    Page<Company> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
