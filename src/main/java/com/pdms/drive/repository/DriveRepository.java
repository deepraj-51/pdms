package com.pdms.drive.repository;

import com.pdms.drive.entity.Drive;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;

import java.util.Optional;

public interface DriveRepository extends JpaRepository<Drive, Long>, JpaSpecificationExecutor<Drive> {
    @Query(value = "SELECT EXISTS(SELECT 1 FROM rounds WHERE drive_id=?1 AND status <> 'COMPLETED')", nativeQuery = true)
    boolean hasUnfinishedRounds(Long driveId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Drive> findForUpdateById(Long id);

    // Applicants can share the drive lock. Status changes wait for submissions to finish.
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Drive> findForApplicationById(Long id);

    // Join-table edits also need to fire the existing drives.updated_at trigger.
    @Modifying(flushAutomatically = true)
    @Query("update Drive d set d.updatedByUserId = ?2 where d.id = ?1")
    void recordEditor(Long id, Long actorId);

    @Override
    @EntityGraph(attributePaths = {"company", "branches"})
    Optional<Drive> findById(Long id);

    @Override
    @EntityGraph(attributePaths = "company")
    Page<Drive> findAll(Specification<Drive> spec, Pageable pageable);
}
