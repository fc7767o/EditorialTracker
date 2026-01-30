package com.editorialbot.database;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class YearRepository {

    public static boolean createYear(int yearValue) {
        String sql = "INSERT INTO years (year_value) VALUES (?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, yearValue);
            int rowsAffected = pstmt.executeUpdate();

            if (rowsAffected > 0) {
                // Создаем 4 выпуска для этого года
                createIssuesForYear(yearValue);
                return true;
            }

        } catch (SQLException e) {
            System.err.println("Ошибка создания года: " + e.getMessage());
        }

        return false;
    }

    private static void createIssuesForYear(int yearValue) {
        String getYearIdSql = "SELECT id FROM years WHERE year_value = ?";
        String insertIssueSql = "INSERT INTO issues (year_id, issue_number, name) VALUES (?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement getYearStmt = conn.prepareStatement(getYearIdSql);
             PreparedStatement insertIssueStmt = conn.prepareStatement(insertIssueSql)) {

            getYearStmt.setInt(1, yearValue);
            ResultSet rs = getYearStmt.executeQuery();

            if (rs.next()) {
                int yearId = rs.getInt("id");

                // Создаем 4 выпуска
                for (int i = 1; i <= 4; i++) {
                    insertIssueStmt.setInt(1, yearId);
                    insertIssueStmt.setInt(2, i);
                    insertIssueStmt.setString(3, "Выпуск " + yearValue + "-" + i);
                    insertIssueStmt.addBatch();
                }

                insertIssueStmt.executeBatch();
            }

        } catch (SQLException e) {
            System.err.println("Ошибка создания выпусков: " + e.getMessage());
        }
    }

    public static List<String> getAllYears() {
        List<String> years = new ArrayList<>();
        String sql = "SELECT year_value FROM years ORDER BY year_value DESC";

        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                years.add(String.valueOf(rs.getInt("year_value")));
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения списка годов: " + e.getMessage());
        }

        return years;
    }

    public static Integer getActiveYearId() {
        String sql = "SELECT id FROM years WHERE is_active = TRUE LIMIT 1";

        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            if (rs.next()) {
                return rs.getInt("id");
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения активного года: " + e.getMessage());
        }

        return null;
    }
}