package com.pdms.recruiter.repository;

import com.pdms.recruiter.entity.RecruiterProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface RecruiterRepository extends JpaRepository<RecruiterProfile, Long>,
        JpaSpecificationExecutor<RecruiterProfile> {
    @Override
    @EntityGraph(attributePaths = {"user", "company"})
    Optional<RecruiterProfile> findById(Long id);

    @EntityGraph(attributePaths = {"user", "company"})
    Optional<RecruiterProfile> findByUser_Id(Long userId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<RecruiterProfile> findForUpdateById(Long id);

    boolean existsByUser_Id(Long userId);

    @Override
    @EntityGraph(attributePaths = {"user", "company"})
    List<RecruiterProfile> findAllById(Iterable<Long> ids);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM drive_recruiters WHERE recruiter_id = :id)", nativeQuery = true)
    boolean hasDriveAssignments(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"user", "company"})
    Page<RecruiterProfile> findAll(Specification<RecruiterProfile> spec, Pageable pageable);
}
