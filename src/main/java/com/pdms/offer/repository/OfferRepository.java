package com.pdms.offer.repository;

import com.pdms.offer.entity.Offer;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

public interface OfferRepository extends JpaRepository<Offer,Long>, JpaSpecificationExecutor<Offer> {
    boolean existsByApplication_Id(Long applicationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Offer> findForUpdateById(Long id);

    @Query(value="""
            SELECT * FROM offers WHERE status='OFFERED' AND response_deadline <= statement_timestamp()
            ORDER BY response_deadline,id LIMIT 1 FOR UPDATE SKIP LOCKED
            """,nativeQuery=true)
    Optional<Offer> nextDue();

    @Override
    @EntityGraph(attributePaths={"application.drive.company","application.student"})
    Page<Offer> findAll(Specification<Offer> spec, Pageable pageable);
}
