package com.pdms.round.repository;

import com.pdms.round.entity.Round;
import org.springframework.data.jpa.repository.*;
import java.util.*;

public interface RoundRepository extends JpaRepository<Round, Long> {
    List<Round> findByDriveIdOrderBySeqNo(long driveId);

    @Query("select r.driveId from Round r where r.id=?1")
    Optional<Long> driveId(long id);
}
