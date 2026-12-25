package com.pdms.application.repository;

import com.pdms.application.entity.Application;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;

import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {
    interface Target {
        Long getStudentId();
        Long getDriveId();
    }

    @Query("select a.student.id as studentId, a.drive.id as driveId from Application a where a.id=?1")
    Optional<Target> findTarget(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Application> findForUpdateByStudent_IdAndDrive_Id(Long studentId, Long driveId);

    @Query("select a.drive.id from Application a where a.id = ?1 and a.student.id = ?2")
    Optional<Long> findOwnedDriveId(Long applicationId, Long studentId);

    @EntityGraph(attributePaths = "drive.company")
    Optional<Application> findByIdAndStudent_User_Id(Long id, Long userId);

    @Override
    @EntityGraph(attributePaths = {"student.branch", "student.user", "drive.company"})
    Page<Application> findAll(Specification<Application> spec, Pageable page);
}
