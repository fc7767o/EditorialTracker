package com.editorialbot.database;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MaterialRepository {

    public static int addMaterial(int issueId, String type, String title, String author,
                                  String assignedEditor, Date deadline) {
        String sql = "INSERT INTO materials (issue_id, material_type, title, author, " +
                "assigned_editor, deadline, status) VALUES (?, ?, ?, ?, ?, ?, 'draft')";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setInt(1, issueId);
            pstmt.setString(2, type);
            pstmt.setString(3, title);
            pstmt.setString(4, author);
            pstmt.setString(5, assignedEditor);
            pstmt.setDate(6, deadline);

            int affectedRows = pstmt.executeUpdate();

            if (affectedRows > 0) {
                ResultSet rs = pstmt.getGeneratedKeys();
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }

        } catch (SQLException e) {
            System.err.println("Ошибка добавления материала: " + e.getMessage());
        }

        return -1;
    }

    public static List<Map<String, Object>> getMaterialsByIssue(int issueId, String statusFilter) {
        List<Map<String, Object>> materials = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT id, material_type, title, author, assigned_editor, deadline, status, " +
                        "DATE_FORMAT(deadline, '%d.%m.%Y') as deadline_formatted " +
                        "FROM materials WHERE issue_id = ?"
        );

        if (statusFilter != null && !statusFilter.equals("all")) {
            sql.append(" AND status = ?");
        }

        sql.append(" ORDER BY status, deadline");

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql.toString())) {

            pstmt.setInt(1, issueId);
            if (statusFilter != null && !statusFilter.equals("all")) {
                pstmt.setString(2, statusFilter);
            }

            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                Map<String, Object> material = new HashMap<>();
                material.put("id", rs.getInt("id"));
                material.put("type", rs.getString("material_type"));
                material.put("title", rs.getString("title"));
                material.put("author", rs.getString("author"));
                material.put("assignedEditor", rs.getString("assigned_editor"));
                material.put("deadline", rs.getString("deadline_formatted"));
                material.put("status", rs.getString("status"));
                materials.add(material);
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения материалов: " + e.getMessage());
        }

        return materials;
    }

    public static boolean updateMaterialStatus(int materialId, String newStatus, Long changedBy) {
        String getOldStatusSql = "SELECT status FROM materials WHERE id = ?";
        String updateStatusSql = "UPDATE materials SET status = ? WHERE id = ?";
        String insertHistorySql = "INSERT INTO status_history (material_id, old_status, new_status, changed_by) VALUES (?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);

            // Получаем старый статус
            String oldStatus = null;
            try (PreparedStatement pstmt = conn.prepareStatement(getOldStatusSql)) {
                pstmt.setInt(1, materialId);
                ResultSet rs = pstmt.executeQuery();
                if (rs.next()) {
                    oldStatus = rs.getString("status");
                }
            }

            // Обновляем статус
            try (PreparedStatement pstmt = conn.prepareStatement(updateStatusSql)) {
                pstmt.setString(1, newStatus);
                pstmt.setInt(2, materialId);
                int rowsAffected = pstmt.executeUpdate();

                if (rowsAffected > 0) {
                    // Записываем в историю
                    try (PreparedStatement historyStmt = conn.prepareStatement(insertHistorySql)) {
                        historyStmt.setInt(1, materialId);
                        historyStmt.setString(2, oldStatus);
                        historyStmt.setString(3, newStatus);
                        historyStmt.setLong(4, changedBy);
                        historyStmt.executeUpdate();
                    }

                    conn.commit();
                    return true;
                }
            }

            conn.rollback();

        } catch (SQLException e) {
            System.err.println("Ошибка обновления статуса материала: " + e.getMessage());
        }

        return false;
    }

    public static Map<String, Integer> getMaterialStats(int issueId) {
        Map<String, Integer> stats = new HashMap<>();
        String sql = "SELECT status, COUNT(*) as count FROM materials WHERE issue_id = ? GROUP BY status";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, issueId);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                stats.put(rs.getString("status"), rs.getInt("count"));
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения статистики: " + e.getMessage());
        }

        return stats;
    }

    public static List<Map<String, Object>> getUpcomingDeadlines(int days) {
        List<Map<String, Object>> materials = new ArrayList<>();
        String sql = "SELECT m.id, m.title, m.author, m.deadline, m.status, " +
                "DATE_FORMAT(m.deadline, '%d.%m.%Y') as deadline_formatted, " +
                "i.name as issue_name " +
                "FROM materials m JOIN issues i ON m.issue_id = i.id " +
                "WHERE m.deadline BETWEEN CURDATE() AND DATE_ADD(CURDATE(), INTERVAL ? DAY) " +
                "AND m.status NOT IN ('ready', 'layout') " +
                "ORDER BY m.deadline";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, days);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                Map<String, Object> material = new HashMap<>();
                material.put("id", rs.getInt("id"));
                material.put("title", rs.getString("title"));
                material.put("author", rs.getString("author"));
                material.put("deadline", rs.getString("deadline_formatted"));
                material.put("status", rs.getString("status"));
                material.put("issueName", rs.getString("issue_name"));
                materials.add(material);
            }

        } catch (SQLException e) {
            System.err.println("Ошибка получения приближающихся дедлайнов: " + e.getMessage());
        }

        return materials;
    }

    public static List<Map<String, Object>> searchMaterials(String keyword) {
        List<Map<String, Object>> materials = new ArrayList<>();
        String sql = "SELECT m.id, m.title, m.author, m.status, m.material_type, " +
                "DATE_FORMAT(m.deadline, '%d.%m.%Y') as deadline_formatted, " +
                "i.name as issue_name " +
                "FROM materials m JOIN issues i ON m.issue_id = i.id " +
                "WHERE m.title LIKE ? OR m.author LIKE ? " +
                "ORDER BY m.deadline DESC LIMIT 20";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            String searchPattern = "%" + keyword + "%";
            pstmt.setString(1, searchPattern);
            pstmt.setString(2, searchPattern);

            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                Map<String, Object> material = new HashMap<>();
                material.put("id", rs.getInt("id"));
                material.put("title", rs.getString("title"));
                material.put("author", rs.getString("author"));
                material.put("status", rs.getString("status"));
                material.put("type", rs.getString("material_type"));
                material.put("deadline", rs.getString("deadline_formatted"));
                material.put("issueName", rs.getString("issue_name"));
                materials.add(material);
            }

        } catch (SQLException e) {
            System.err.println("Ошибка поиска материалов: " + e.getMessage());
        }

        return materials;
    }
}