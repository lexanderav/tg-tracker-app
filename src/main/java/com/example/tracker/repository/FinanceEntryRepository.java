package com.example.tracker.repository;

import com.example.tracker.model.FinanceEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FinanceEntryRepository extends JpaRepository<FinanceEntry, Long> {
    List<FinanceEntry> findByTelegramUserIdOrderByCreatedAtDesc(Long telegramUserId);
}
