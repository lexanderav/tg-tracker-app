package com.example.tracker.controller;

import com.example.tracker.model.EntryType;
import com.example.tracker.model.FinanceEntry;
import com.example.tracker.model.TodoTask;
import com.example.tracker.repository.FinanceEntryRepository;
import com.example.tracker.repository.TodoTaskRepository;
import com.example.tracker.service.TelegramInitDataService;
import com.example.tracker.service.TelegramInitDataService.TelegramUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class TrackerController {

    public record CreateEntryDto(
            @NotNull EntryType type,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(max = 60) String category,
            @Size(max = 240) String note
    ) {
    }

    public record CreateTaskDto(
            @NotBlank @Size(max = 180) String title
    ) {
    }

    public record SummaryDto(
            BigDecimal income,
            BigDecimal expense,
            BigDecimal balance,
            Map<String, BigDecimal> expensesByCategory
    ) {
    }

    private final FinanceEntryRepository financeRepository;
    private final TodoTaskRepository taskRepository;
    private final TelegramInitDataService initDataService;

    public TrackerController(
            FinanceEntryRepository financeRepository,
            TodoTaskRepository taskRepository,
            TelegramInitDataService initDataService
    ) {
        this.financeRepository = financeRepository;
        this.taskRepository = taskRepository;
        this.initDataService = initDataService;
    }

    @GetMapping("/entries")
    public List<FinanceEntry> listEntries(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        return financeRepository.findByTelegramUserIdOrderByCreatedAtDesc(user.id());
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public FinanceEntry createEntry(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData,
            @Valid @RequestBody CreateEntryDto dto
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        FinanceEntry entry = new FinanceEntry();
        entry.setTelegramUserId(user.id());
        entry.setType(dto.type());
        entry.setAmount(dto.amount());
        entry.setCategory(dto.category().trim());
        entry.setNote(dto.note() == null ? "" : dto.note().trim());
        return financeRepository.save(entry);
    }

    @DeleteMapping("/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEntry(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData,
            @PathVariable Long id
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        FinanceEntry entry = financeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!entry.getTelegramUserId().equals(user.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        financeRepository.delete(entry);
    }

    @GetMapping("/summary")
    public SummaryDto summary(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        List<FinanceEntry> entries = financeRepository.findByTelegramUserIdOrderByCreatedAtDesc(user.id());

        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();

        for (FinanceEntry e : entries) {
            if (e.getType() == EntryType.INCOME) {
                income = income.add(e.getAmount());
            } else {
                expense = expense.add(e.getAmount());
                byCategory.merge(e.getCategory(), e.getAmount(), BigDecimal::add);
            }
        }
        return new SummaryDto(income, expense, income.subtract(expense), byCategory);
    }

    @GetMapping("/tasks")
    public List<TodoTask> listTasks(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        return taskRepository.findByTelegramUserIdOrderByDoneAscCreatedAtDesc(user.id());
    }

    @PostMapping("/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TodoTask createTask(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData,
            @Valid @RequestBody CreateTaskDto dto
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        TodoTask task = new TodoTask();
        task.setTelegramUserId(user.id());
        task.setTitle(dto.title().trim());
        return taskRepository.save(task);
    }

    @PatchMapping("/tasks/{id}/toggle")
    public TodoTask toggleTask(
            @RequestHeader(value = "X-Telegram-Init-Data", required = false) String initData,
            @PathVariable Long id
    ) {
        TelegramUser user = initDataService.resolveUser(initData);
        TodoTask task = taskRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!task.getTelegramUserId().equals(user.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        task.setDone(!task.isDone());
        return taskRepository.save(task);
    }
}
