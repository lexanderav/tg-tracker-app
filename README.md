# Трекер финансов и задач + Telegram Mini App

Сервис на **Java 21 + Spring Boot 3 + PostgreSQL + Docker Compose**:
- Учёт доходов и расходов по категориям + подсчёт баланса и статистики.
- Список задач с отметкой выполнения.
- Telegram Mini App с адаптацией под тему Telegram.
- Telegram-бот: кнопка Mini App по `/start`, быстрое добавление расхода сообщением вида `500 Кофе` и сводка по команде `/stats`.

## Быстрый старт (Docker Compose)

1. Скопируйте `.env.example` в `.env` и заполните `TELEGRAM_BOT_TOKEN` (и `TELEGRAM_MINI_APP_URL` после настройки HTTPS на VPS).
2. Запустите:
   ```bash
   docker compose up -d --build
   ```
3. Локально в браузере сервис доступен на `http://localhost:8082`.
