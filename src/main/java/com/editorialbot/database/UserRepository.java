package com.editorialbot.database;

import java.sql.*;
import java.util.HashMap;
import java.util.Map;

public class UserRepository {

    public static void registerUser(Long telegramId, String username, String firstName, String lastName) {
        String sql = "INSERT INTO users (telegram_id, username, first_name, last_name) VALUES (?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE username = ?, first_name = ?, last_name = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, telegramId);
            pstmt.setString(2, username);
            pstmt.setString(3, firstName);
            pstmt.setString(4, lastName);
            pstmt.setString(5, username);
            pstmt.setString(6, firstName);
            pstmt.setString(7, lastName);

            pstmt.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Ошибка регистрации пользователя: " + e.getMessage());
        }
    }

    public static String getUserRole(Long telegramId) {
        String sql = "SELECT role FROM users WHERE telegram_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                return rs.getString("role");
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения роли пользователя: " + e.getMessage());
        }

        return "author"; // роль по умолчанию
    }

    public static boolean isAdmin(Long telegramId) {
        String role = getUserRole(telegramId);
        return "admin".equals(role);
    }

    public static boolean isEditorOrAdmin(Long telegramId) {
        String role = getUserRole(telegramId);
        return "admin".equals(role) || "editor".equals(role);
    }

    public static void setUserRole(Long telegramId, String role) {
        String sql = "UPDATE users SET role = ? WHERE telegram_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, role);
            pstmt.setLong(2, telegramId);
            pstmt.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Ошибка изменения роли пользователя: " + e.getMessage());
        }
    }

    public static Map<String, Object> getUserInfo(Long telegramId) {
        String sql = "SELECT id, username, first_name, last_name, role FROM users WHERE telegram_id = ?";
        Map<String, Object> userInfo = new HashMap<>();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                userInfo.put("id", rs.getInt("id"));
                userInfo.put("username", rs.getString("username"));
                userInfo.put("firstName", rs.getString("first_name"));
                userInfo.put("lastName", rs.getString("last_name"));
                userInfo.put("role", rs.getString("role"));
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения информации о пользователе: " + e.getMessage());
        }

        return userInfo;
    }

    public static Integer getUserIdFromTelegramId(Long telegramId) {
        String sql = "SELECT id FROM users WHERE telegram_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, telegramId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                return rs.getInt("id");
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения ID пользователя: " + e.getMessage());
        }

        return null;
    }
}