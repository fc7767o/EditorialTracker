package com.editorialbot.database;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class IssueRepository {

    public static List<Map<String, Object>> getIssuesForYear(int yearId) {
        List<Map<String, Object>> issues = new ArrayList<>();
        String sql = "SELECT id, issue_number, name, is_active FROM issues WHERE year_id = ? ORDER BY issue_number";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, yearId);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                Map<String, Object> issue = new HashMap<>();
                issue.put("id", rs.getInt("id"));
                issue.put("number", rs.getInt("issue_number"));
                issue.put("name", rs.getString("name"));
                issue.put("isActive", rs.getBoolean("is_active"));
                issues.add(issue);
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения выпусков: " + e.getMessage());
        }

        return issues;
    }

    public static void setActiveIssue(int userId, int issueId) {
        String sql = "INSERT INTO user_active_issue (user_id, issue_id) VALUES (?, ?) " +
                "ON DUPLICATE KEY UPDATE issue_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, userId);
            pstmt.setInt(2, issueId);
            pstmt.setInt(3, issueId);
            pstmt.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Ошибка установки активного выпуска: " + e.getMessage());
        }
    }

    public static Integer getUserActiveIssueId(int userId) {
        String sql = "SELECT issue_id FROM user_active_issue WHERE user_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, userId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                return rs.getInt("issue_id");
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения активного выпуска пользователя: " + e.getMessage());
        }

        return null;
    }

    public static Map<String, Object> getIssueInfo(int issueId) {
        Map<String, Object> issueInfo = new HashMap<>();
        String sql = "SELECT i.id, i.issue_number, i.name, y.year_value " +
                "FROM issues i JOIN years y ON i.year_id = y.id WHERE i.id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, issueId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                issueInfo.put("id", rs.getInt("id"));
                issueInfo.put("number", rs.getInt("issue_number"));
                issueInfo.put("name", rs.getString("name"));
                issueInfo.put("year", rs.getInt("year_value"));
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения информации о выпуске: " + e.getMessage());
        }

        return issueInfo;
    }
}