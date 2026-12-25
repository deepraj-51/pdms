package com.pdms.round.repository;

import com.pdms.round.entity.RoundResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ResultRepository extends JpaRepository<RoundResult, Long> {
    List<RoundResult> findByRoundIdAndApplicationIdIn(long roundId, java.util.Collection<Long> applications);
}
