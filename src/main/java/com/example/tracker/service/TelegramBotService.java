package com.example.tracker.service;

import com.example.tracker.config.TelegramProperties;
import com.example.tracker.model.EntryType;
import com.example.tracker.model.FinanceEntry;
import com.example.tracker.repository.FinanceEntryRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class TelegramBotService {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotService.class);
    private static final Pattern QUICK_EXPENSE = Pattern.compile("^([+-]?\\d+(?:[.,]\\d{1,2})?)\\s+(.+)$");

    private final TelegramProperties properties;
    private final FinanceEntryRepository financeRepository;
    private final RestClient restClient;
    private long lastUpdateId = 0L;

    public TelegramBotService(TelegramProperties properties, FinanceEntryRepository financeRepository) {
        this.properties = properties;
        this.financeRepository = financeRepository;
        this.restClient = RestClient.builder()
                .baseUrl("https://api.telegram.org")
                .build();
    }

    @Scheduled(fixedDelay = 2000)
    public void pollUpdates() {
        if (!properties.hasBotToken()) {
            return;
        }
        try {
            JsonNode response = restClient.get()
                    .uri("/bot{token}/getUpdates?offset={offset}&timeout=1",
                            properties.botToken(), lastUpdateId + 1)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.path("ok").asBoolean(false)) {
                return;
            }
            for (JsonNode update : response.path("result")) {
                long updateId = update.path("update_id").asLong(0L);
                if (updateId > lastUpdateId) {
                    lastUpdateId = updateId;
                }
                handleUpdate(update);
            }
        } catch (Exception ex) {
            log.warn("Telegram polling failed: {}", ex.getMessage());
        }
    }

    private void handleUpdate(JsonNode update) {
        if (!update.has("message")) {
            return;
        }
        JsonNode msg = update.get("message");
        long chatId = msg.path("chat").path("id").asLong(0L);
        long userId = msg.path("from").path("id").asLong(chatId);
        String text = msg.path("text").asText("").trim();
        if (chatId == 0 || text.isEmpty()) {
            return;
        }

        if (text.startsWith("/start")) {
            sendStart(chatId);
        } else if (text.startsWith("/stats")) {
            sendStats(chatId, userId);
        } else {
            tryQuickEntry(chatId, userId, text);
        }
    }

    private void sendStart(long chatId) {
        String text = """
                Привет! Это трекер финансов и задач.

                Быстрый ввод прямо в чат:
                • 450 Кофе — запишет расход 450 ₽
                • +15000 Фриланс — запишет доход 15 000 ₽
                • /stats — покажет баланс и итоги

                Полный интерфейс и задачи — в Mini App по кнопке ниже.
                """;
        boolean isHttps = properties.miniAppUrl() != null && properties.miniAppUrl().startsWith("https://");
        Map<String, Object> markup = isHttps
                ? Map.of("inline_keyboard", List.of(
                        List.of(Map.of("text", "Открыть трекер (Mini App)",
                                "web_app", Map.of("url", properties.miniAppUrl())))
                ))
                : null;
        sendMessage(chatId, text, markup);
    }

    private void sendStats(long chatId, long userId) {
        List<FinanceEntry> entries = financeRepository.findByTelegramUserIdOrderByCreatedAtDesc(userId);
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        for (FinanceEntry e : entries) {
            if (e.getType() == EntryType.INCOME) {
                income = income.add(e.getAmount());
            } else {
                expense = expense.add(e.getAmount());
            }
        }
        BigDecimal balance = income.subtract(expense);
        String msg = """
                Сводка:
                Доходы: %s ₽
                Расходы: %s ₽
                Баланс: %s ₽
                """.formatted(income.toPlainString(), expense.toPlainString(), balance.toPlainString());
        sendMessage(chatId, msg, null);
    }

    private void tryQuickEntry(long chatId, long userId, String text) {
        Matcher m = QUICK_EXPENSE.matcher(text);
        if (!m.matches()) {
            return;
        }
        String rawAmount = m.group(1).replace(',', '.');
        boolean isIncome = rawAmount.startsWith("+");
        BigDecimal amount = new BigDecimal(rawAmount.replace("+", "").replace("-", ""));
        String label = m.group(2).trim();

        FinanceEntry entry = new FinanceEntry();
        entry.setTelegramUserId(userId);
        entry.setType(isIncome ? EntryType.INCOME : EntryType.EXPENSE);
        entry.setAmount(amount);
        entry.setCategory(label.length() > 60 ? label.substring(0, 60) : label);
        entry.setNote("Быстрый ввод из бота");
        financeRepository.save(entry);

        String kind = isIncome ? "Доход" : "Расход";
        sendMessage(chatId, kind + " " + amount.toPlainString() + " ₽ (" + entry.getCategory() + ") сохранён.", null);
    }

    private void sendMessage(long chatId, String text, Map<String, Object> replyMarkup) {
        try {
            Map<String, Object> body = replyMarkup == null
                    ? Map.of("chat_id", chatId, "text", text)
                    : Map.of("chat_id", chatId, "text", text, "reply_markup", replyMarkup);

            restClient.post()
                    .uri("/bot{token}/sendMessage", properties.botToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to send Telegram message: {}", ex.getMessage());
        }
    }
}
