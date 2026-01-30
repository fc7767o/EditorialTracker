package com.editorialbot;

import com.editorialbot.bot.EditorialBot;
import com.editorialbot.config.BotConfig;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

public class Main {
    public static void main(String[] args) {
        try {
            System.out.println("Запуск EditorialTracker бота...");

            TelegramBotsApi botsApi = new TelegramBotsApi(DefaultBotSession.class);
            EditorialBot bot = new EditorialBot();

            botsApi.registerBot(bot);

            System.out.println("Бот успешно запущен!");

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("Остановка бота...");
                com.editorialbot.database.DatabaseConnection.closeConnection();
            }));

        } catch (TelegramApiException e) {
            System.err.println("Ошибка запуска бота: " + e.getMessage());
            e.printStackTrace();
        }
    }
}