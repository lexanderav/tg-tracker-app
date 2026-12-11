package com.example.tracker.repository;

import com.example.tracker.model.TodoTask;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TodoTaskRepository extends JpaRepository<TodoTask, Long> {
    List<TodoTask> findByTelegramUserIdOrderByDoneAscCreatedAtDesc(Long telegramUserId);
}
