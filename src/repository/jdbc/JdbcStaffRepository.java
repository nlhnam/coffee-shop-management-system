package repository.jdbc;

import exception.DataAccessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Staff;
import model.StaffRole;
import repository.Repositories.StaffRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import annotation.Author;
@Author(
        name = "Tín",
        branch = "feat/db-core",
        task = "Lưu trữ File .dat/.bak (FR-12, NFR-05), CSDL SQL Server & JDBC Core (FR-13)"
)
/** Cai dat StaffRepository bang JDBC + PreparedStatement (SQL Server, bang staff). */
public class JdbcStaffRepository implements StaffRepository {

    private static final String SELECT = "SELECT id, name, phone, role FROM staff";

    private static final int ERR_DUPLICATE_KEY = 2627;   // vi pham PRIMARY KEY
    private static final int ERR_UNIQUE_INDEX = 2601;    // vi pham unique index

    private static String normalize(String id) {
        return id == null ? null : id.trim().toUpperCase();
    }

    private static Staff map(ResultSet rs) throws SQLException {
        return new Staff(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("phone"),
                StaffRole.valueOf(rs.getString("role")));
    }

    @Override
    public List<Staff> findAll() {
        String sql = SELECT + " ORDER BY id";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Staff> list = new ArrayList<>();
            while (rs.next()) {
                list.add(map(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DataAccessException("Loi doc danh sach nhan vien: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<Staff> findById(String id) {
        String key = normalize(id);
        if (key == null) {
            return Optional.empty();
        }
        String sql = SELECT + " WHERE id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Loi tim nhan vien " + key + ": " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsById(String id) {
        String key = normalize(id);
        if (key == null) {
            return false;
        }
        String sql = "SELECT 1 FROM staff WHERE id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Loi kiem tra nhan vien " + key + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void insert(Staff s) throws DuplicateIdException {
        String sql = "INSERT INTO staff (id, name, phone, role) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, s.getId());
            ps.setNString(2, s.getName());
            ps.setString(3, s.getPhone());
            ps.setString(4, s.getRole().name());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == ERR_DUPLICATE_KEY || e.getErrorCode() == ERR_UNIQUE_INDEX) {
                throw new DuplicateIdException("nhân viên", s.getId());
            }
            throw new DataAccessException("Loi them nhan vien " + s.getId() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public boolean update(Staff s) throws NotFoundException {
        String sql = "UPDATE staff SET name = ?, phone = ?, role = ? WHERE id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setNString(1, s.getName());
            ps.setString(2, s.getPhone());
            ps.setString(3, s.getRole().name());
            ps.setString(4, s.getId());
            if (ps.executeUpdate() == 0) {
                throw new NotFoundException("nhân viên", s.getId());
            }
            return true;
        } catch (SQLException e) {
            throw new DataAccessException("Loi cap nhat nhan vien " + s.getId() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public boolean deleteById(String id) throws NotFoundException {
        String key = normalize(id);
        if (key == null) {
            throw new NotFoundException("nhân viên", id);
        }
        String sql = "DELETE FROM staff WHERE id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            if (ps.executeUpdate() == 0) {
                throw new NotFoundException("nhân viên", id);
            }
            return true;
        } catch (SQLException e) {
            throw new DataAccessException("Loi xoa nhan vien " + key
                    + " (co the nhan vien da co hoa don): " + e.getMessage(), e);
        }
    }
}