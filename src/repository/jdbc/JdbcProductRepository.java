
package repository.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import annotation.Author;
import exception.DataAccessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Criteria.ProductCriteria;
import model.Page;
import model.Product;
import model.ProductStatus;
import repository.Repositories.ProductRepository;
@Author(
        name = "Thiện",
        branch = "feat/catalog",
        task = "Quản lý Danh mục & Sản phẩm (FR-01, FR-02), Nhập kho lô (FR-07)"
)

public class JdbcProductRepository implements ProductRepository {

    // 1. Lấy tất cả sản phẩm
    @Override
    public List<Product> findAll() {
        String sql = """
                SELECT id, name, category_id, price, stock, status
                FROM products
                ORDER BY id
                """;

        List<Product> products = new ArrayList<>();

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                products.add(mapRow(rs));
            }

            return products;

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi lấy danh sách sản phẩm: " + e.getMessage(), e);
        }
    }

    // 2. Tìm sản phẩm theo ID
    @Override
    public Optional<Product> findById(String id) {
        String sql = """
                SELECT id, name, category_id, price, stock, status
                FROM products
                WHERE id = ?
                """;

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }

            return Optional.empty();

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi tìm sản phẩm " + id + ": " + e.getMessage(), e);
        }
    }

    // 3. Kiểm tra ID tồn tại
    @Override
    public boolean existsById(String id) {
        String sql = "SELECT 1 FROM products WHERE id = ?";

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi kiểm tra sản phẩm " + id + ": " + e.getMessage(), e);
        }
    }

    // 4. Thêm sản phẩm
    @Override
    public void insert(Product product) throws DuplicateIdException {
        String sql = """
                INSERT INTO products (id, name, category_id, price, stock, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, product.getId());
            ps.setNString(2, product.getName());
            ps.setString(3, product.getCategoryId());
            ps.setDouble(4, product.getPrice());
            ps.setInt(5, product.getStock());
            ps.setString(6, product.getStatus().name());

            ps.executeUpdate();

        } catch (SQLException e) {
            if (e.getErrorCode() == 2627 || e.getErrorCode() == 2601) {
                throw new DuplicateIdException("Product", product.getId());
            }

            throw new DataAccessException(
                    "Lỗi khi thêm sản phẩm: " + e.getMessage(), e);
        }
    }

    // 5. Cập nhật sản phẩm
    @Override
    public boolean update(Product product) throws NotFoundException {
        String sql = """
                UPDATE products
                SET name = ?, category_id = ?, price = ?, stock = ?, status = ?
                WHERE id = ?
                """;

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setNString(1, product.getName());
            ps.setString(2, product.getCategoryId());
            ps.setDouble(3, product.getPrice());
            ps.setInt(4, product.getStock());
            ps.setString(5, product.getStatus().name());
            ps.setString(6, product.getId());

            int affectedRows = ps.executeUpdate();

            if (affectedRows == 0) {
                throw new NotFoundException("Product", product.getId());
            }

            return true;

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi cập nhật sản phẩm: " + e.getMessage(), e);
        }
    }

    // 6. Xóa sản phẩm
    @Override
    public boolean deleteById(String id) throws NotFoundException {
        String sql = "DELETE FROM products WHERE id = ?";

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, id);

            int affectedRows = ps.executeUpdate();

            if (affectedRows == 0) {
                throw new NotFoundException("Product", id);
            }

            return true;

        } catch (SQLException e) {
            if (e.getErrorCode() == 547) {
                throw new DataAccessException(
                        "Không thể xóa sản phẩm vì sản phẩm đã được sử dụng trong hóa đơn.", e);
            }

            throw new DataAccessException(
                    "Lỗi khi xóa sản phẩm: " + e.getMessage(), e);
        }
    }

    // 7. Tìm sản phẩm theo danh mục
    @Override
    public List<Product> findByCategory(String categoryId) {
        String sql = """
                SELECT id, name, category_id, price, stock, status
                FROM products
                WHERE category_id = ?
                ORDER BY id
                """;

        List<Product> products = new ArrayList<>();

        try (Connection conn = DBConnect.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, categoryId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    products.add(mapRow(rs));
                }
            }

            return products;

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi tìm sản phẩm theo danh mục: " + e.getMessage(), e);
        }
    }

    // 8. Tìm kiếm, lọc và phân trang
    @Override
    public Page<Product> search(ProductCriteria criteria, int page, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("Kích thước trang phải >= 1");
        }

        // Tạo điều kiện WHERE động
        SqlFilter filter = new SqlFilter();

        if (criteria != null) {

            // Tìm kiếm theo tên hoặc mã sản phẩm
            if (criteria.keyword() != null && !criteria.keyword().isBlank()) {
                String keyword = criteria.keyword().trim()
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_")
                        .replace("[", "\\[");

                filter.and(
                        "(name LIKE ? ESCAPE '\\' OR id LIKE ? ESCAPE '\\')",
                        "%" + keyword + "%",
                        "%" + keyword + "%");
            }

            // Lọc theo các điều kiện khác

            if (criteria.categoryId() != null && !criteria.categoryId().isBlank()) {
                filter.and("category_id = ?", criteria.categoryId().trim());
            }

            filter.andIf(criteria.minPrice() != null,
                    "price >= ?", criteria.minPrice());

            filter.andIf(criteria.maxPrice() != null,
                    "price <= ?", criteria.maxPrice());

            if (criteria.status() != null) {
                filter.and("status = ?", criteria.status().name());
            }

            filter.andIf(criteria.lowStockOnly(),
                    "stock < 10");
        }

        String where = filter.whereClause();

        // Truy vấn tổng số sản phẩm thỏa điều kiện
        String countSql = "SELECT COUNT(*) FROM products" + where;

        long totalItems;

        try (Connection conn = DBConnect.getConnection()) {

            try (PreparedStatement countPs = conn.prepareStatement(countSql)) {
                filter.bind(countPs);

                try (ResultSet rs = countPs.executeQuery()) {
                    rs.next();
                    totalItems = rs.getLong(1);
                }
            }

            // Tính trang hợp lệ
            int totalPages = totalItems == 0
                    ? 1
                    : (int) Math.ceil((double) totalItems / size);

            int currentPage = Math.max(1, Math.min(page, totalPages));
            long offset = (long) (currentPage - 1) * size;

            // Truy vấn dữ liệu của trang hiện tại
            String dataSql = """
                    SELECT id, name, category_id, price, stock, status
                    FROM products
                    """ + where + """
                    ORDER BY id
                    OFFSET ? ROWS
                    FETCH NEXT ? ROWS ONLY
                    """;

            List<Product> products = new ArrayList<>();

            try (PreparedStatement dataPs = conn.prepareStatement(dataSql)) {

                // Bind các tham số WHERE trước
                int nextIndex = filter.bind(dataPs);

                // Bind OFFSET và FETCH NEXT
                dataPs.setLong(nextIndex++, offset);
                dataPs.setInt(nextIndex, size);

                try (ResultSet rs = dataPs.executeQuery()) {
                    while (rs.next()) {
                        products.add(mapRow(rs));
                    }
                }
            }

            return new Page<>(products, currentPage, size, totalItems);

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi khi tìm kiếm sản phẩm: " + e.getMessage(), e);
        }
    }

    // 9. Nhập kho hàng loạt - FR-07
    @Override
    public void addStock(Map<String, Integer> quantities) throws NotFoundException {
        if (quantities == null) {
            throw new IllegalArgumentException("Danh sách nhập kho không được null");
        }

        if (quantities.isEmpty()) {
            return;
        }

        // Kiểm tra dữ liệu đầu vào trước khi mở transaction
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            String id = entry.getKey();
            Integer quantity = entry.getValue();

            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("Mã sản phẩm không được rỗng");
            }

            if (quantity == null || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Số lượng nhập phải lớn hơn 0: " + id);
            }
        }

        String checkSql = "SELECT 1 FROM products WHERE id = ?";
        String updateSql = "UPDATE products SET stock = stock + ? WHERE id = ?";

        try (Connection conn = DBConnect.getConnection()) {

            // Bắt đầu transaction
            conn.setAutoCommit(false);

            try {
                // Bước 1: Kiểm tra toàn bộ mã sản phẩm
                try (PreparedStatement checkPs = conn.prepareStatement(checkSql)) {
                    for (String id : quantities.keySet()) {
                        checkPs.setString(1, id.trim().toUpperCase());

                        try (ResultSet rs = checkPs.executeQuery()) {
                            if (!rs.next()) {
                                throw new NotFoundException("Product", id);
                            }
                        }
                    }
                }

                // Bước 2: Đưa các lệnh UPDATE vào batch
                try (PreparedStatement updatePs = conn.prepareStatement(updateSql)) {
                    for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
                        updatePs.setInt(1, entry.getValue());
                        updatePs.setString(2, entry.getKey().trim().toUpperCase());
                        updatePs.addBatch();
                    }

                    // Bước 3: Thực thi toàn bộ batch
                    int[] results = updatePs.executeBatch();

                    // Kiểm tra kết quả từng lệnh UPDATE
                    for (int result : results) {
                        if (result == 0 || result == Statement.EXECUTE_FAILED) {
                            throw new SQLException(
                                    "Có sản phẩm không được cập nhật tồn kho.");
                        }
                    }
                }

                // Bước 4: Xác nhận transaction
                conn.commit();

            } catch (NotFoundException | SQLException | RuntimeException e) {
                // Có lỗi: hủy toàn bộ thay đổi
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }

                if (e instanceof NotFoundException notFound) {
                    throw notFound;
                }

                if (e instanceof RuntimeException runtime) {
                    throw runtime;
                }

                throw new DataAccessException(
                        "Lỗi khi nhập kho: " + e.getMessage(), e);
            }

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Lỗi transaction nhập kho: " + e.getMessage(), e);
        }
    }

    // Chuyển một dòng ResultSet thành Product
    private Product mapRow(ResultSet rs) throws SQLException {
        return new Product(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("category_id"),
                rs.getDouble("price"),
                rs.getInt("stock"),
                ProductStatus.valueOf(rs.getString("status")));
    }
}
