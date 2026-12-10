package repository.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import exception.DataAccessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Category;
import repository.Repositories.CategoryRepository;

public class JdbcCategoryRepository implements CategoryRepository{

    // 1. Lấy tất cả danh mục
    @Override 
    public List<Category> findAll(){
        String sql = "SELECT id, name FROM categories ORDER BY id";
        List<Category> categories = new ArrayList<>();
        try (Connection conn = DBConnect.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql);
            ResultSet rs = ps.executeQuery()) {
            
            while(rs.next()) {
                categories.add(mapRow(rs));
            }
            return categories;
        } catch (SQLException e) {
            throw new DataAccessException(
                "Lỗi khi lấy danh sách danh mục: " + e.getMessage() , e);
        }
    }

    // 2. Tìm danh mục theo ID
    @Override 
    public Optional<Category> findById (String id) {
        String sql = "SELECT id, name FROM categories WHERE id = ?";
        try (Connection conn = DBConnect.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {
            
                ps.setString(1, id);
                
                try(ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapRow(rs));
                    }
                }
                return Optional.empty();
        } catch (SQLException e) {
            throw new DataAccessException(
                "Lỗi khi tìm danh mục " + id + ": " + e.getMessage(), e);
        }
    }

    // 3. Kiểm tra ID có tồn tại hay không
    @Override 
    public boolean existsById(String id) {
        String sql = "SELECT 1 FROM categories WHERE id = ?";

        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi kiểm tra danh mục " + id + ": " + e.getMessage(), e);
        }
    }

    // 4. Thêm danh mục
    @Override
    public void insert(Category category) throws DuplicateIdException{
        String sql = "INSERT INTO categories(id, name) VALUES (?, ?)";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, category.getId());
            ps.setNString(2, category.getName());

            ps.executeUpdate();

        } catch (SQLException e) {
            // SQL Server: 2627 = Primary key violation
            // SQL Server: 2601 = Duplicate unique index
            if (e.getErrorCode() == 2627 || e.getErrorCode() == 2601) {
                throw new DuplicateIdException("Category", category.getId());
            }

            throw new DataAccessException(
                    "Lỗi khi thêm danh mục: " + e.getMessage(), e);
        }
    }

    // 5. Cập nhật danh mục
    @Override
    public boolean update(Category category) throws NotFoundException {
        String sql = "UPDATE categories SET name = ? WHERE id = ?";

        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setNString(1, category.getName());
            ps.setString(2, category.getId());

            int affectedRows = ps.executeUpdate();

            if (affectedRows == 0) {
                throw new NotFoundException("Category", category.getId());
            }

            return true;

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi cập nhật danh mục: " + e.getMessage(), e);
        }
    }

    // 6. Xoá danh mục
    @Override 
    public boolean deleteById(String id) throws NotFoundException{
        String sql = "DELETE FROM categories WHERE id = ?";
        try(Connection conn = DBConnect.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {
            
            ps.setString(1, id);

            int affectedRows = ps.executeUpdate();

            if (affectedRows == 0) {
                throw new NotFoundException("Category", id);
            }
            
            return true;

        } catch (SQLException e) {
               if (e.getErrorCode() == 547) {
                    throw new DataAccessException(
                        "Không thể xóa danh mục vì vẫn còn sản phẩm thuộc danh mục này.", e);
                }
                
            throw new DataAccessException(
                "Lỗi khi xóa danh mục: " + e.getMessage(), e);
        }      
    }


      // Chuyển một dòng ResultSet thành đối tượng Category
    private Category mapRow(ResultSet rs) throws SQLException {
        return new Category(
            rs.getString("id"),
            rs.getString("name")
            );
        }

}
