package com.editorialbot.bot;

import com.editorialbot.config.BotConfig;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.*;

public class EditorialBot extends TelegramLongPollingBot {
    // Хранилище состояний пользователей для многошаговых операций
    private final Map<Long, UserState> userStates = new HashMap<>();

    // Enum для состояний пользователя
    private enum UserStateType {
        IDLE,
        ADDING_MATERIAL_TYPE,
        ADDING_MATERIAL_TITLE,
        ADDING_MATERIAL_AUTHOR,
        ADDING_MATERIAL_EDITOR,
        ADDING_MATERIAL_DEADLINE
    }

    private static class UserState {
        UserStateType type;
        Map<String, String> data = new HashMap<>();

        UserState(UserStateType type) {
            this.type = type;
        }
    }

    @Override
    public String getBotUsername() {
        return BotConfig.getBotUsername();
    }

    @Override
    public String getBotToken() {
        return BotConfig.getBotToken();
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasMessage() && update.getMessage().hasText()) {
            handleMessage(update.getMessage().getChatId(), update.getMessage());
        }
    }

    private void handleMessage(Long chatId, org.telegram.telegrambots.meta.api.objects.Message message) {
        String text = message.getText();
        Long userId = message.getFrom().getId();
        String userName = message.getFrom().getUserName();
        String firstName = message.getFrom().getFirstName();
        String lastName = message.getFrom().getLastName();

        // Регистрируем/обновляем пользователя
        com.editorialbot.database.UserRepository.registerUser(userId, userName, firstName, lastName);

        // Проверяем состояние пользователя
        UserState state = userStates.get(userId);
        if (state != null && state.type != UserStateType.IDLE) {
            handleUserState(chatId, userId, text, state);
            return;
        }

        // Обработка команд
        if (text.startsWith("/")) {
            handleCommand(chatId, userId, text);
        } else {
            sendMessage(chatId, "Используйте команды из меню или начните с /start");
        }
    }

    private void showIssuesList(Long chatId, Long userId) {
        try {
            // Получаем активный год
            Integer activeYearId = com.editorialbot.database.YearRepository.getActiveYearId();

            if (activeYearId == null) {
                sendMessage(chatId, "❌ Нет активного года. Сначала создайте год: /new_year 2026");
                return;
            }

            // Получаем список выпусков для года
            List<Map<String, Object>> issues = com.editorialbot.database.IssueRepository.getIssuesForYear(activeYearId);

            if (issues.isEmpty()) {
                sendMessage(chatId, "❌ Нет выпусков для этого года.");
                return;
            }

            StringBuilder response = new StringBuilder("📚 Выпуски " + getYearFromId(activeYearId) + " года:\n\n");

            for (Map<String, Object> issue : issues) {
                String status = (Boolean) issue.get("isActive") ? "✅ Активен" : "❌ Не активен";
                response.append("Выпуск ").append(issue.get("number"))
                        .append(": ").append(issue.get("name"))
                        .append("\nСтатус: ").append(status)
                        .append("\nВыбрать: /setissue ").append(issue.get("number"))
                        .append("\n────────────────────\n");
            }

            response.append("\nЧтобы выбрать выпуск, отправьте: /setissue <номер>");

            sendMessage(chatId, response.toString());

        } catch (Exception e) {
            System.err.println("Ошибка показа списка выпусков: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при получении списка выпусков.");
        }
    }

    private String getYearFromId(int yearId) {
        // Простой метод для получения года по ID
        // Можно улучшить, добавив запрос к БД
        return "2026"; // временное значение
    }

    private void handleSetIssueCommand(Long chatId, Long userId, String issueNumberStr) {
        if (!com.editorialbot.database.UserRepository.isEditorOrAdmin(userId)) {
            sendMessage(chatId, "❌ У вас нет прав для выбора выпуска.");
            return;
        }

        try {
            int issueNumber = Integer.parseInt(issueNumberStr);

            if (issueNumber < 1 || issueNumber > 4) {
                sendMessage(chatId, "❌ Номер выпуска должен быть от 1 до 4.");
                return;
            }

            // Получаем активный год
            Integer activeYearId = com.editorialbot.database.YearRepository.getActiveYearId();

            if (activeYearId == null) {
                sendMessage(chatId, "❌ Нет активного года. Сначала создайте год: /new_year 2026");
                return;
            }

            // Получаем ID выпуска
            Integer issueId = getIssueIdByNumber(activeYearId, issueNumber);

            if (issueId == null) {
                sendMessage(chatId, "❌ Выпуск не найден.");
                return;
            }

            // Получаем ID пользователя в БД
            Integer userIdDb = com.editorialbot.database.UserRepository.getUserIdFromTelegramId(userId);

            if (userIdDb == null) {
                sendMessage(chatId, "❌ Ошибка: пользователь не найден в системе.");
                return;
            }

            // Устанавливаем активный выпуск
            com.editorialbot.database.IssueRepository.setActiveIssue(userIdDb, issueId);

            sendMessage(chatId, "✅ Выпуск " + issueNumber + " выбран как активный.\n" +
                    "Теперь вы можете добавлять материалы: /add");

        } catch (NumberFormatException e) {
            sendMessage(chatId, "❌ Неверный формат номера выпуска. Должно быть число 1-4.");
        } catch (Exception e) {
            System.err.println("Ошибка выбора выпуска: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при выборе выпуска.");
        }
    }

    private Integer getIssueIdByNumber(int yearId, int issueNumber) {
        List<Map<String, Object>> issues = com.editorialbot.database.IssueRepository.getIssuesForYear(yearId);

        for (Map<String, Object> issue : issues) {
            if ((Integer) issue.get("number") == issueNumber) {
                return (Integer) issue.get("id");
            }
        }

        return null;
    }

    private void handleCommand(Long chatId, Long userId, String command) {
        switch (command.toLowerCase()) {
            case "/start":
                sendWelcomeMessage(chatId, userId);
                break;
            case "/add":
                if (com.editorialbot.database.UserRepository.isEditorOrAdmin(userId)) {
                    startAddMaterialProcess(chatId, userId);
                } else {
                    sendMessage(chatId, "❌ У вас нет прав для добавления материалов.");
                }
                break;
            case "/list":
                if (com.editorialbot.database.UserRepository.isEditorOrAdmin(userId)) {
                    showMaterialList(chatId, userId);
                } else {
                    sendMessage(chatId, "❌ У вас нет прав для просмотра списка.");
                }
                break;
            case "/progress":
                if (com.editorialbot.database.UserRepository.isEditorOrAdmin(userId)) {
                    showProgress(chatId, userId);
                } else {
                    sendMessage(chatId, "❌ У вас нет прав для просмотра прогресса.");
                }
                break;
            case "/deadlines":
                showDeadlines(chatId);
                break;
            case "/find":
                sendMessage(chatId, "Введите команду в формате: /find <ключевое слово>");
                break;
            case "/status":
                sendMessage(chatId, "Введите команду в формате: /status <ID материала> <новый статус>");
                break;
            case "/help":
                sendHelpMessage(chatId, userId);
                break;
            case "/issues":
                if (com.editorialbot.database.UserRepository.isEditorOrAdmin(userId)) {
                    showIssuesList(chatId, userId);
                } else {
                    sendMessage(chatId, "❌ У вас нет прав для управления выпусками.");
                }
                break;

            case "/setissue":
                sendMessage(chatId, "Используйте: /setissue <номер выпуска 1-4> или выберите из списка /issues");
                break;
            default:
                if (command.startsWith("/find ")) {
                    handleFindCommand(chatId, command.substring(6));
                } else if (command.startsWith("/status ")) {
                    handleStatusCommand(chatId, userId, command.substring(8));
                } else if (command.startsWith("/new_year ")) {
                    handleNewYearCommand(chatId, userId, command.substring(10));
                } else if (command.startsWith("/setissue ")) {
                    handleSetIssueCommand(chatId, userId, command.substring(10));
                } else {
                    sendMessage(chatId, "Неизвестная команда. Используйте /help для списка команд.");
                }
        }
    }

    private void handleUserState(Long chatId, Long userId, String text, UserState state) {
        switch (state.type) {
            case ADDING_MATERIAL_TYPE:
                if (text.equalsIgnoreCase("статья") || text.equalsIgnoreCase("интервью") ||
                        text.equalsIgnoreCase("актуально")) {
                    state.data.put("type", text.toLowerCase());
                    state.type = UserStateType.ADDING_MATERIAL_TITLE;
                    sendMessage(chatId, "Введите название материала:");
                } else {
                    sendMessage(chatId, "Пожалуйста, выберите тип материала: Статья, Интервью или Актуально");
                }
                break;

            case ADDING_MATERIAL_TITLE:
                state.data.put("title", text);
                state.type = UserStateType.ADDING_MATERIAL_AUTHOR;
                sendMessage(chatId, "Введите автора материала:");
                break;

            case ADDING_MATERIAL_AUTHOR:
                state.data.put("author", text);
                state.type = UserStateType.ADDING_MATERIAL_EDITOR;
                sendMessage(chatId, "Введите ответственного редактора (можно указать @username):");
                break;

            case ADDING_MATERIAL_EDITOR:
                state.data.put("editor", text);
                state.type = UserStateType.ADDING_MATERIAL_DEADLINE;
                sendMessage(chatId, "Введите дедлайн в формате ДД.ММ.ГГГГ (например, 15.03.2026):");
                break;

            case ADDING_MATERIAL_DEADLINE:
                if (com.editorialbot.utils.DateUtils.isValidDate(text)) {
                    state.data.put("deadline", text);
                    completeAddMaterial(chatId, userId, state);
                    userStates.remove(userId);
                } else {
                    sendMessage(chatId, "❌ Неверный формат даты. Введите в формате ДД.ММ.ГГГГ:");
                }
                break;
        }
    }

    private void startAddMaterialProcess(Long chatId, Long userId) {
        UserState state = new UserState(UserStateType.ADDING_MATERIAL_TYPE);
        userStates.put(userId, state);

        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText("Выберите тип материала:");

        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        List<KeyboardRow> keyboard = new ArrayList<>();

        KeyboardRow row1 = new KeyboardRow();
        row1.add("Статья");
        row1.add("Интервью");

        KeyboardRow row2 = new KeyboardRow();
        row2.add("Актуально");

        keyboard.add(row1);
        keyboard.add(row2);

        keyboardMarkup.setKeyboard(keyboard);
        keyboardMarkup.setResizeKeyboard(true);
        keyboardMarkup.setOneTimeKeyboard(true);

        message.setReplyMarkup(keyboardMarkup);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            System.err.println("Ошибка отправки сообщения: " + e.getMessage());
        }
    }

    private void completeAddMaterial(Long chatId, Long userId, UserState state) {
        try {
            // Получаем ID пользователя в БД
            Integer userIdDb = com.editorialbot.database.UserRepository.getUserIdFromTelegramId(userId);

            if (userIdDb == null) {
                sendMessage(chatId, "❌ Ошибка: пользователь не найден в системе.");
                return;
            }

            // Проверяем активный выпуск
            Integer activeIssueId = com.editorialbot.database.IssueRepository.getUserActiveIssueId(userIdDb);

            if (activeIssueId == null) {
                sendMessage(chatId, "❌ Сначала выберите активный выпуск!\n" +
                        "Посмотреть список выпусков: /issues\n" +
                        "Выбрать выпуск: /setissue <номер 1-4>");
                return;
            }

            // Преобразуем тип материала
            String type = state.data.get("type");
            String dbType;
            switch (type) {
                case "статья": dbType = "article"; break;
                case "интервью": dbType = "interview"; break;
                case "актуально": dbType = "actual"; break;
                default: dbType = "article";
            }

            java.sql.Date deadline = com.editorialbot.utils.DateUtils.parseDate(state.data.get("deadline"));

            int materialId = com.editorialbot.database.MaterialRepository.addMaterial(
                    activeIssueId,
                    dbType,
                    state.data.get("title"),
                    state.data.get("author"),
                    state.data.get("editor"),
                    deadline
            );

            if (materialId > 0) {
                sendMessage(chatId, "✅ Материал успешно добавлен!\n" +
                        "ID: " + materialId + "\n" +
                        "Тип: " + state.data.get("type") + "\n" +
                        "Название: " + state.data.get("title") + "\n" +
                        "Автор: " + state.data.get("author") + "\n" +
                        "Дедлайн: " + state.data.get("deadline"));
            } else {
                sendMessage(chatId, "❌ Ошибка при добавлении материала.");
            }

        } catch (Exception e) {
            System.err.println("Ошибка завершения добавления материала: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при добавлении материала.");
        }
    }

    private void showMaterialList(Long chatId, Long userId) {
        try {
            Map<String, Object> userInfo = com.editorialbot.database.UserRepository.getUserInfo(userId);
            Integer userIdDb = (Integer) userInfo.get("id");

            if (userIdDb == null) {
                sendMessage(chatId, "❌ Ошибка: пользователь не найден в системе.");
                return;
            }

            Integer activeIssueId = com.editorialbot.database.IssueRepository.getUserActiveIssueId(userIdDb);

            if (activeIssueId == null) {
                sendMessage(chatId, "❌ Сначала выберите активный выпуск!");
                return;
            }

            List<Map<String, Object>> materials = com.editorialbot.database.MaterialRepository.getMaterialsByIssue(activeIssueId, "all");

            if (materials.isEmpty()) {
                sendMessage(chatId, "📭 В этом выпуске пока нет материалов.");
                return;
            }

            StringBuilder response = new StringBuilder("📋 Материалы в текущем выпуске:\n\n");

            for (Map<String, Object> material : materials) {
                String typeRu;
                switch ((String) material.get("type")) {
                    case "article": typeRu = "📄 Статья"; break;
                    case "interview": typeRu = "🎤 Интервью"; break;
                    case "actual": typeRu = "🔥 Актуально"; break;
                    default: typeRu = "📄 Статья";
                }

                String statusRu;
                switch ((String) material.get("status")) {
                    case "draft": statusRu = "📝 Черновик"; break;
                    case "review": statusRu = "👀 На рецензии"; break;
                    case "corrections": statusRu = "✏️ Правки"; break;
                    case "ready": statusRu = "✅ Готово"; break;
                    case "layout": statusRu = "🎨 В верстке"; break;
                    default: statusRu = "📝 Черновик";
                }

                response.append("ID: ").append(material.get("id"))
                        .append("\n").append(typeRu)
                        .append("\n📌 ").append(material.get("title"))
                        .append("\n👤 Автор: ").append(material.get("author"))
                        .append("\n📅 Дедлайн: ").append(material.get("deadline"))
                        .append("\n").append(statusRu)
                        .append("\n────────────────────\n");
            }

            sendMessage(chatId, response.toString());

        } catch (Exception e) {
            System.err.println("Ошибка показа списка материалов: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при получении списка материалов.");
        }
    }

    private void showProgress(Long chatId, Long userId) {
        try {
            Map<String, Object> userInfo = com.editorialbot.database.UserRepository.getUserInfo(userId);
            Integer userIdDb = (Integer) userInfo.get("id");

            if (userIdDb == null) {
                sendMessage(chatId, "❌ Ошибка: пользователь не найден в системе.");
                return;
            }

            Integer activeIssueId = com.editorialbot.database.IssueRepository.getUserActiveIssueId(userIdDb);

            if (activeIssueId == null) {
                sendMessage(chatId, "❌ Сначала выберите активный выпуск!");
                return;
            }

            Map<String, Object> issueInfo = com.editorialbot.database.IssueRepository.getIssueInfo(activeIssueId);
            Map<String, Integer> stats = com.editorialbot.database.MaterialRepository.getMaterialStats(activeIssueId);

            StringBuilder response = new StringBuilder();
            response.append("📊 Прогресс по выпуску: ")
                    .append(issueInfo.get("year")).append("-").append(issueInfo.get("number"))
                    .append("\n").append(issueInfo.get("name"))
                    .append("\n\n");

            int total = stats.values().stream().mapToInt(Integer::intValue).sum();
            response.append("Всего материалов: ").append(total).append("\n\n");

            // Статистика по статусам
            String[] statuses = {"draft", "review", "corrections", "ready", "layout"};
            String[] statusNames = {"Черновик", "На рецензии", "Правки", "Готово", "В верстке"};

            for (int i = 0; i < statuses.length; i++) {
                int count = stats.getOrDefault(statuses[i], 0);
                response.append(statusNames[i]).append(": ").append(count).append("\n");
            }

            sendMessage(chatId, response.toString());

        } catch (Exception e) {
            System.err.println("Ошибка показа прогресса: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при получении прогресса.");
        }
    }

    private void showDeadlines(Long chatId) {
        try {
            List<Map<String, Object>> deadlines = com.editorialbot.database.MaterialRepository.getUpcomingDeadlines(7);

            if (deadlines.isEmpty()) {
                sendMessage(chatId, "✅ На ближайшую неделю дедлайнов нет!");
                return;
            }

            StringBuilder response = new StringBuilder("⏰ Приближающиеся дедлайны (7 дней):\n\n");

            for (Map<String, Object> material : deadlines) {
                response.append("📌 ").append(material.get("title"))
                        .append("\n👤 ").append(material.get("author"))
                        .append("\n📅 ").append(material.get("deadline"))
                        .append("\n📁 ").append(material.get("issueName"))
                        .append("\n────────────────────\n");
            }

            sendMessage(chatId, response.toString());

        } catch (Exception e) {
            System.err.println("Ошибка показа дедлайнов: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при получении дедлайнов.");
        }
    }

    private void handleFindCommand(Long chatId, String keyword) {
        if (keyword.trim().isEmpty()) {
            sendMessage(chatId, "❌ Введите ключевое слово для поиска.");
            return;
        }

        try {
            List<Map<String, Object>> results = com.editorialbot.database.MaterialRepository.searchMaterials(keyword);

            if (results.isEmpty()) {
                sendMessage(chatId, "🔍 По запросу \"" + keyword + "\" ничего не найдено.");
                return;
            }

            StringBuilder response = new StringBuilder("🔍 Результаты поиска \"" + keyword + "\":\n\n");

            for (Map<String, Object> material : results) {
                String typeRu;
                switch ((String) material.get("type")) {
                    case "article": typeRu = "📄 Статья"; break;
                    case "interview": typeRu = "🎤 Интервью"; break;
                    case "actual": typeRu = "🔥 Актуально"; break;
                    default: typeRu = "📄 Статья";
                }

                response.append("ID: ").append(material.get("id"))
                        .append("\n").append(typeRu)
                        .append("\n📌 ").append(material.get("title"))
                        .append("\n👤 ").append(material.get("author"))
                        .append("\n📅 ").append(material.get("deadline"))
                        .append("\n📁 ").append(material.get("issueName"))
                        .append("\n────────────────────\n");
            }

            sendMessage(chatId, response.toString());

        } catch (Exception e) {
            System.err.println("Ошибка поиска: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при поиске.");
        }
    }

    private void handleStatusCommand(Long chatId, Long userId, String args) {
        if (!com.editorialbot.database.UserRepository.isEditorOrAdmin(userId)) {
            sendMessage(chatId, "❌ У вас нет прав для изменения статуса.");
            return;
        }

        String[] parts = args.trim().split("\\s+", 2);
        if (parts.length != 2) {
            sendMessage(chatId, "❌ Формат команды: /status <ID материала> <новый статус>\n" +
                    "Доступные статусы: draft, review, corrections, ready, layout");
            return;
        }

        try {
            int materialId = Integer.parseInt(parts[0]);
            String newStatus = parts[1].toLowerCase();

            // Проверяем валидность статуса
            if (!Arrays.asList("draft", "review", "corrections", "ready", "layout").contains(newStatus)) {
                sendMessage(chatId, "❌ Неверный статус. Используйте: draft, review, corrections, ready, layout");
                return;
            }

            boolean success = com.editorialbot.database.MaterialRepository.updateMaterialStatus(materialId, newStatus, userId);

            if (success) {
                sendMessage(chatId, "✅ Статус материала ID " + materialId + " изменен на: " + newStatus);
            } else {
                sendMessage(chatId, "❌ Не удалось изменить статус. Проверьте ID материала.");
            }

        } catch (NumberFormatException e) {
            sendMessage(chatId, "❌ Неверный формат ID материала. Должно быть число.");
        } catch (Exception e) {
            System.err.println("Ошибка изменения статуса: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при изменении статуса.");
        }
    }

    private void handleNewYearCommand(Long chatId, Long userId, String yearStr) {
        if (!com.editorialbot.database.UserRepository.isAdmin(userId)) {
            sendMessage(chatId, "❌ Только администратор может создавать новые годы.");
            return;
        }

        try {
            int year = Integer.parseInt(yearStr);

            if (year < 2020 || year > 2030) {
                sendMessage(chatId, "❌ Год должен быть в диапазоне 2020-2030.");
                return;
            }

            boolean success = com.editorialbot.database.YearRepository.createYear(year);

            if (success) {
                sendMessage(chatId, "✅ Год " + year + " успешно создан с 4 выпусками.");
            } else {
                sendMessage(chatId, "❌ Не удалось создать год. Возможно, он уже существует.");
            }

        } catch (NumberFormatException e) {
            sendMessage(chatId, "❌ Неверный формат года. Должно быть число (например: 2026).");
        } catch (Exception e) {
            System.err.println("Ошибка создания года: " + e.getMessage());
            sendMessage(chatId, "❌ Произошла ошибка при создании года.");
        }
    }

    private void sendWelcomeMessage(Long chatId, Long userId) {
        String role = com.editorialbot.database.UserRepository.getUserRole(userId);
        String roleName;

        switch (role) {
            case "admin": roleName = "Администратор"; break;
            case "editor": roleName = "Редактор"; break;
            default: roleName = "Автор";
        }

        String welcome = "👋 Добро пожаловать в EditorialTracker!\n" +
                "Ваша роль: " + roleName + "\n\n";

        // Проверяем активный выпуск для редакторов и админов
        if ("editor".equals(role) || "admin".equals(role)) {
            Integer userIdDb = com.editorialbot.database.UserRepository.getUserIdFromTelegramId(userId);
            if (userIdDb != null) {
                Integer activeIssueId = com.editorialbot.database.IssueRepository.getUserActiveIssueId(userIdDb);
                if (activeIssueId == null) {
                    welcome += "⚠️ Активный выпуск не выбран!\n" +
                            "Чтобы начать работу:\n" +
                            "1. Посмотреть выпуски: /issues\n" +
                            "2. Выбрать выпуск: /setissue <номер>\n\n";
                } else {
                    Map<String, Object> issueInfo = com.editorialbot.database.IssueRepository.getIssueInfo(activeIssueId);
                    welcome += "✅ Активный выпуск: " + issueInfo.get("year") + "-" + issueInfo.get("number") +
                            " (" + issueInfo.get("name") + ")\n\n";
                }
            }
        }

        welcome += "📚 Основные команды:\n" +
                "/add - Добавить новый материал\n" +
                "/list - Показать все материалы в текущем выпуске\n" +
                "/progress - Показать прогресс по выпуску\n" +
                "/deadlines - Показать приближающиеся дедлайны\n" +
                "/find <текст> - Поиск материалов\n" +
                "/status <id> <статус> - Изменить статус материала\n" +
                "/issues - Показать все выпуски\n" +
                "/setissue <номер> - Выбрать активный выпуск\n" +
                "/help - Полная справка\n\n";

        if ("admin".equals(role)) {
            welcome += "⚙️ Команды администратора:\n" +
                    "/new_year <год> - Создать новый рабочий год\n" +
                    "/users - Управление пользователями\n";
        }

        sendMessage(chatId, welcome);
    }

    private void sendHelpMessage(Long chatId, Long userId) {
        String role = com.editorialbot.database.UserRepository.getUserRole(userId);

        StringBuilder help = new StringBuilder("📖 Справка по командам EditorialTracker\n\n");

        help.append("📋 Общие команды:\n");
        help.append("/start - Начальное меню\n");
        help.append("/help - Эта справка\n");
        help.append("/deadlines - Дедлайны на неделю вперед\n\n");

        if ("editor".equals(role) || "admin".equals(role)) {
            help.append("✏️ Команды редактора:\n");
            help.append("/add - Добавить материал (запустит пошаговый процесс)\n");
            help.append("/list - Список материалов в текущем выпуске\n");
            help.append("/progress - Статистика по выпуску\n");
            help.append("/find <текст> - Поиск по названию/автору\n");
            help.append("/status <id> <статус> - Изменить статус\n");
            help.append("   Статусы: draft, review, corrections, ready, layout\n\n");
        }

        if ("admin".equals(role)) {
            help.append("⚙️ Команды администратора:\n");
            help.append("/new_year <год> - Создать год с 4 выпусками\n");
        }

        help.append("📝 Процесс добавления материала:\n");
        help.append("1. /add\n");
        help.append("2. Выбрать тип (Статья/Интервью/Актуально)\n");
        help.append("3. Ввести название\n");
        help.append("4. Ввести автора\n");
        help.append("5. Ввести редактора\n");
        help.append("6. Ввести дедлайн (ДД.ММ.ГГГГ)\n");

        sendMessage(chatId, help.toString());
    }

    private void sendMessage(Long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId.toString());
        message.setText(text);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            System.err.println("Ошибка отправки сообщения: " + e.getMessage());
        }
    }
}