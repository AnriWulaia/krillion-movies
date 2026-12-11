package com.krillion.daily;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailySetRepository extends JpaRepository<DailySet, Long> {

    Optional<DailySet> findByPlayDate(LocalDate playDate);

    /** Sets of days before the given date that still need finalizing, oldest first. */
    List<DailySet> findByStatusAndPlayDateBeforeOrderByPlayDateAsc(DailySetStatus status, LocalDate date);
}
