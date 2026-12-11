package repository.jdbc;

import exception.BusinessException;
import exception.DataAccessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Criteria.InvoiceCriteria;
import model.Criteria.InvoiceSort;
import model.Criteria.InvoiceSummary;
import model.Invoice;
import model.InvoiceDetail;
import model.InvoiceStatus;
import model.Page;
import model.PaymentMethod;
import repository.Repositories.InvoiceRepository;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class JdbcInvoiceRepository implements InvoiceRepository {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Override
    public List<Invoice> findAll() {
        String sqlInvoices = """
                SELECT id, staff_id, invoice_date, payment_method, discount_percent, status
                FROM invoices
                ORDER BY invoice_date DESC, id ASC
                """;
        String sqlDetails = """
                SELECT invoice_id, product_id, quantity, unit_price
                FROM invoice_details
                """;

        Map<String, Invoice> invoiceMap = new LinkedHashMap<>();
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement psInv = conn.prepareStatement(sqlInvoices);
             ResultSet rsInv = psInv.executeQuery()) {

            while (rsInv.next()) {
                Invoice inv = mapInvoiceHeader(rsInv);
                invoiceMap.put(inv.getId(), inv);
            }

            if (!invoiceMap.isEmpty()) {
                try (PreparedStatement psDet = conn.prepareStatement(sqlDetails);
                     ResultSet rsDet = psDet.executeQuery()) {
                    while (rsDet.next()) {
                        String invId = rsDet.getString("invoice_id");
                        Invoice inv = invoiceMap.get(invId);
                        if (inv != null) {
                            inv.getDetails().add(new InvoiceDetail(
                                    rsDet.getString("product_id"),
                                    rsDet.getInt("quantity"),
                                    rsDet.getDouble("unit_price")
                            ));
                        }
                    }
                }
            }
            return new ArrayList<>(invoiceMap.values());
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi truy vấn danh sách hóa đơn: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<Invoice> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String cleanId = id.trim().toUpperCase();
        String sqlInv = """
                SELECT id, staff_id, invoice_date, payment_method, discount_percent, status
                FROM invoices
                WHERE id = ?
                """;
        String sqlDet = """
                SELECT product_id, quantity, unit_price
                FROM invoice_details
                WHERE invoice_id = ?
                """;

        try (Connection conn = DBConnect.getConnection();
             PreparedStatement psInv = conn.prepareStatement(sqlInv)) {
            psInv.setString(1, cleanId);
            try (ResultSet rsInv = psInv.executeQuery()) {
                if (!rsInv.next()) {
                    return Optional.empty();
                }
                Invoice inv = mapInvoiceHeader(rsInv);
                try (PreparedStatement psDet = conn.prepareStatement(sqlDet)) {
                    psDet.setString(1, cleanId);
                    try (ResultSet rsDet = psDet.executeQuery()) {
                        while (rsDet.next()) {
                            inv.getDetails().add(new InvoiceDetail(
                                    rsDet.getString("product_id"),
                                    rsDet.getInt("quantity"),
                                    rsDet.getDouble("unit_price")
                            ));
                        }
                    }
                }
                return Optional.of(inv);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi tìm hóa đơn '" + cleanId + "': " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM invoices WHERE id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kiểm tra tồn tại hóa đơn: " + e.getMessage(), e);
        }
    }

    /**
     * Chèn thẳng hóa đơn lịch sử và chi tiết (dùng cho SampleData / MigrationService,
     * không trừ lại tồn kho hiện tại của sản phẩm).
     */
    @Override
    public void insert(Invoice entity) throws DuplicateIdException {
        if (existsById(entity.getId())) {
            throw new DuplicateIdException("hóa đơn", entity.getId());
        }

        String insertInvSql = """
                INSERT INTO invoices (id, staff_id, invoice_date, payment_method, discount_percent, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        String insertDetSql = """
                INSERT INTO invoice_details (invoice_id, product_id, quantity, unit_price)
                VALUES (?, ?, ?, ?)
                """;

        try (Connection conn = DBConnect.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement psInv = conn.prepareStatement(insertInvSql)) {
                    psInv.setString(1, entity.getId());
                    psInv.setString(2, entity.getStaffId());
                    psInv.setTimestamp(3, Timestamp.valueOf(entity.getCreatedAt()));
                    psInv.setString(4, entity.getPaymentMethod().name());
                    psInv.setInt(5, entity.getDiscountPercent());
                    psInv.setString(6, entity.getStatus().name());
                    psInv.executeUpdate();
                }

                if (!entity.getDetails().isEmpty()) {
                    try (PreparedStatement psDet = conn.prepareStatement(insertDetSql)) {
                        for (InvoiceDetail item : entity.getDetails()) {
                            psDet.setString(1, entity.getId());
                            psDet.setString(2, item.getProductId());
                            psDet.setInt(3, item.getQuantity());
                            psDet.setDouble(4, item.getUnitPrice());
                            psDet.addBatch();
                        }
                        psDet.executeBatch();
                    }
                }

                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                if (e.getErrorCode() == 2627 || e.getErrorCode() == 2601) {
                    throw new DuplicateIdException("hóa đơn", entity.getId());
                }
                throw new DataAccessException("Lỗi chèn hóa đơn '" + entity.getId() + "': " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kết nối CSDL khi chèn hóa đơn: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean update(Invoice entity) throws NotFoundException {
        String sql = """
                UPDATE invoices
                SET staff_id = ?, invoice_date = ?, payment_method = ?, discount_percent = ?, status = ?
                WHERE id = ?
                """;
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, entity.getStaffId());
            ps.setTimestamp(2, Timestamp.valueOf(entity.getCreatedAt()));
            ps.setString(3, entity.getPaymentMethod().name());
            ps.setInt(4, entity.getDiscountPercent());
            ps.setString(5, entity.getStatus().name());
            ps.setString(6, entity.getId());
            int affected = ps.executeUpdate();
            if (affected == 0) {
                throw new NotFoundException("hóa đơn", entity.getId());
            }
            return true;
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi cập nhật hóa đơn '" + entity.getId() + "': " + e.getMessage(), e);
        }
    }

    @Override
    public boolean deleteById(String id) throws NotFoundException {
        if (id == null || id.isBlank()) {
            throw new NotFoundException("hóa đơn", id);
        }
        String cleanId = id.trim().toUpperCase();
        String delDet = "DELETE FROM invoice_details WHERE invoice_id = ?";
        String delInv = "DELETE FROM invoices WHERE id = ?";

        try (Connection conn = DBConnect.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement psDet = conn.prepareStatement(delDet)) {
                    psDet.setString(1, cleanId);
                    psDet.executeUpdate();
                }
                int affected;
                try (PreparedStatement psInv = conn.prepareStatement(delInv)) {
                    psInv.setString(1, cleanId);
                    affected = psInv.executeUpdate();
                }
                if (affected == 0) {
                    rollbackQuietly(conn);
                    throw new NotFoundException("hóa đơn", id);
                }
                conn.commit();
                return true;
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw new DataAccessException("Lỗi xóa hóa đơn '" + cleanId + "': " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kết nối CSDL khi xóa hóa đơn: " + e.getMessage(), e);
        }
    }

    /**
     * FR-05 & BR-03, BR-04: Lập hóa đơn mới trong Transaction nguyên tử:
     * kiểm tra tồn kho + trạng thái SELLING -> ghi hóa đơn + chi tiết -> trừ kho -> commit.
     */
    @Override
    public void create(Invoice invoice) throws BusinessException, NotFoundException {
        if (invoice.getDetails().isEmpty()) {
            throw new BusinessException("Hóa đơn chưa có món nào");
        }

        String checkInvSql = "SELECT 1 FROM invoices WHERE id = ?";
        String lockProdSql = "SELECT name, stock, status FROM products WITH (UPDLOCK, ROWLOCK) WHERE id = ?";
        String insertInvSql = """
                INSERT INTO invoices (id, staff_id, invoice_date, payment_method, discount_percent, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        String insertDetSql = """
                INSERT INTO invoice_details (invoice_id, product_id, quantity, unit_price)
                VALUES (?, ?, ?, ?)
                """;
        String deductStockSql = "UPDATE products SET stock = stock - ? WHERE id = ?";

        try (Connection conn = DBConnect.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Kiểm tra trùng mã hóa đơn
                try (PreparedStatement psCheck = conn.prepareStatement(checkInvSql)) {
                    psCheck.setString(1, invoice.getId());
                    try (ResultSet rs = psCheck.executeQuery()) {
                        if (rs.next()) {
                            rollbackQuietly(conn);
                            throw new BusinessException("Mã hóa đơn " + invoice.getId() + " đã tồn tại");
                        }
                    }
                }

                // 2. Khóa kiểm tra từng sản phẩm trước khi trừ kho
                try (PreparedStatement psProd = conn.prepareStatement(lockProdSql)) {
                    for (InvoiceDetail item : invoice.getDetails()) {
                        psProd.setString(1, item.getProductId());
                        try (ResultSet rs = psProd.executeQuery()) {
                            if (!rs.next()) {
                                rollbackQuietly(conn);
                                throw new NotFoundException("sản phẩm", item.getProductId());
                            }
                            String name = rs.getString("name");
                            int stock = rs.getInt("stock");
                            String status = rs.getString("status");

                            if ("STOPPED".equalsIgnoreCase(status)) {
                                rollbackQuietly(conn);
                                throw new BusinessException("Sản phẩm " + name + " đã ngừng bán");
                            }
                            if (stock < item.getQuantity()) {
                                rollbackQuietly(conn);
                                throw new BusinessException("Không đủ hàng: " + name + " chỉ còn " + stock);
                            }
                        }
                    }
                }

                // 3. Ghi header hóa đơn
                try (PreparedStatement psInv = conn.prepareStatement(insertInvSql)) {
                    psInv.setString(1, invoice.getId());
                    psInv.setString(2, invoice.getStaffId());
                    psInv.setTimestamp(3, Timestamp.valueOf(invoice.getCreatedAt()));
                    psInv.setString(4, invoice.getPaymentMethod().name());
                    psInv.setInt(5, invoice.getDiscountPercent());
                    psInv.setString(6, invoice.getStatus().name());
                    psInv.executeUpdate();
                }

                // 4. Ghi chi tiết hóa đơn & trừ tồn kho theo lô
                try (PreparedStatement psDet = conn.prepareStatement(insertDetSql);
                     PreparedStatement psStock = conn.prepareStatement(deductStockSql)) {
                    for (InvoiceDetail item : invoice.getDetails()) {
                        psDet.setString(1, invoice.getId());
                        psDet.setString(2, item.getProductId());
                        psDet.setInt(3, item.getQuantity());
                        psDet.setDouble(4, item.getUnitPrice());
                        psDet.addBatch();

                        psStock.setInt(1, item.getQuantity());
                        psStock.setString(2, item.getProductId());
                        psStock.addBatch();
                    }
                    psDet.executeBatch();
                    psStock.executeBatch();
                }

                conn.commit();
            } catch (BusinessException | NotFoundException e) {
                rollbackQuietly(conn);
                throw e;
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw new DataAccessException("Lỗi giao dịch lập hóa đơn '" + invoice.getId() + "': " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kết nối CSDL khi lập hóa đơn: " + e.getMessage(), e);
        }
    }

    /**
     * FR-06 & BR-07: Hủy hóa đơn trong Transaction nguyên tử:
     * chuyển status = CANCELLED và cộng hoàn trả tồn kho cho từng món.
     */
    @Override
    public void cancel(String id) throws BusinessException, NotFoundException {
        if (id == null || id.isBlank()) {
            throw new NotFoundException("hóa đơn", id);
        }
        String cleanId = id.trim().toUpperCase();

        String lockInvSql = "SELECT status FROM invoices WITH (UPDLOCK, ROWLOCK) WHERE id = ?";
        String selectDetSql = "SELECT product_id, quantity FROM invoice_details WHERE invoice_id = ?";
        String cancelInvSql = "UPDATE invoices SET status = 'CANCELLED' WHERE id = ?";
        String restoreStockSql = "UPDATE products SET stock = stock + ? WHERE id = ?";

        try (Connection conn = DBConnect.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement psInv = conn.prepareStatement(lockInvSql)) {
                    psInv.setString(1, cleanId);
                    try (ResultSet rs = psInv.executeQuery()) {
                        if (!rs.next()) {
                            rollbackQuietly(conn);
                            throw new NotFoundException("hóa đơn", id);
                        }
                        if ("CANCELLED".equalsIgnoreCase(rs.getString("status"))) {
                            rollbackQuietly(conn);
                            throw new BusinessException("Hóa đơn " + cleanId + " đã hủy trước đó");
                        }
                    }
                }

                List<int[]> quantities = new ArrayList<>();
                List<String> productIds = new ArrayList<>();
                try (PreparedStatement psDet = conn.prepareStatement(selectDetSql)) {
                    psDet.setString(1, cleanId);
                    try (ResultSet rs = psDet.executeQuery()) {
                        while (rs.next()) {
                            productIds.add(rs.getString("product_id"));
                            quantities.add(new int[]{rs.getInt("quantity")});
                        }
                    }
                }

                try (PreparedStatement psCancel = conn.prepareStatement(cancelInvSql)) {
                    psCancel.setString(1, cleanId);
                    psCancel.executeUpdate();
                }

                if (!productIds.isEmpty()) {
                    try (PreparedStatement psRestore = conn.prepareStatement(restoreStockSql)) {
                        for (int i = 0; i < productIds.size(); i++) {
                            psRestore.setInt(1, quantities.get(i)[0]);
                            psRestore.setString(2, productIds.get(i));
                            psRestore.addBatch();
                        }
                        psRestore.executeBatch();
                    }
                }

                conn.commit();
            } catch (BusinessException | NotFoundException e) {
                rollbackQuietly(conn);
                throw e;
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw new DataAccessException("Lỗi giao dịch hủy hóa đơn '" + cleanId + "': " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kết nối CSDL khi hủy hóa đơn: " + e.getMessage(), e);
        }
    }

    /**
     * FR-09: Tra cứu hóa đơn đa tiêu chí bằng JOIN đa bảng & phân trang SQL Server.
     */
    @Override
    public Page<InvoiceSummary> search(InvoiceCriteria criteria, int page, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("Kích thước trang phải >= 1");
        }
        int safePage = Math.max(1, page);

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (criteria != null) {
            if (criteria.from() != null) {
                where.append(" AND CAST(i.invoice_date AS DATE) >= ? ");
                params.add(Date.valueOf(criteria.from()));
            }
            if (criteria.to() != null) {
                where.append(" AND CAST(i.invoice_date AS DATE) <= ? ");
                params.add(Date.valueOf(criteria.to()));
            }
            if (criteria.staffId() != null && !criteria.staffId().isBlank()) {
                where.append(" AND UPPER(i.staff_id) = ? ");
                params.add(criteria.staffId().trim().toUpperCase());
            }
            if (criteria.status() != null) {
                where.append(" AND i.status = ? ");
                params.add(criteria.status().name());
            }
            if (criteria.method() != null) {
                where.append(" AND i.payment_method = ? ");
                params.add(criteria.method().name());
            }
        }

        InvoiceSort sort = (criteria != null && criteria.sort() != null) ? criteria.sort() : InvoiceSort.DATE_DESC;
        String orderBy = switch (sort) {
            case DATE_ASC -> " ORDER BY i.invoice_date ASC, i.id ASC ";
            case TOTAL_DESC -> " ORDER BY total_amount DESC, i.invoice_date DESC ";
            case TOTAL_ASC -> " ORDER BY total_amount ASC, i.invoice_date DESC ";
            case DATE_DESC -> " ORDER BY i.invoice_date DESC, i.id DESC ";
        };

        String countSql = "SELECT COUNT(*) FROM invoices i " + where;
        String dataSql = """
                SELECT i.id,
                       i.invoice_date,
                       COALESCE(s.name, i.staff_id) AS staff_name,
                       i.payment_method,
                       i.status,
                       COALESCE(SUM(d.quantity * d.unit_price), 0) * (100.0 - i.discount_percent) / 100.0 AS total_amount
                FROM invoices i
                LEFT JOIN staff s ON i.staff_id = s.id
                LEFT JOIN invoice_details d ON i.id = d.invoice_id
                """ + where + """
                GROUP BY i.id, i.invoice_date, i.staff_id, s.name, i.payment_method, i.discount_percent, i.status
                """ + orderBy + """
                OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """;

        try (Connection conn = DBConnect.getConnection()) {
            long totalItems = 0;
            try (PreparedStatement psCount = conn.prepareStatement(countSql)) {
                bindParams(psCount, params);
                try (ResultSet rs = psCount.executeQuery()) {
                    if (rs.next()) {
                        totalItems = rs.getLong(1);
                    }
                }
            }

            int totalPages = (totalItems == 0) ? 1 : (int) Math.ceil((double) totalItems / size);
            int currentPage = Math.min(safePage, totalPages);
            int offset = (currentPage - 1) * size;

            List<InvoiceSummary> items = new ArrayList<>();
            try (PreparedStatement psData = conn.prepareStatement(dataSql)) {
                int idx = bindParams(psData, params);
                psData.setInt(idx++, offset);
                psData.setInt(idx, size);

                try (ResultSet rs = psData.executeQuery()) {
                    while (rs.next()) {
                        items.add(new InvoiceSummary(
                                rs.getString("id"),
                                rs.getTimestamp("invoice_date").toLocalDateTime(),
                                rs.getString("staff_name"),
                                PaymentMethod.valueOf(rs.getString("payment_method")),
                                InvoiceStatus.valueOf(rs.getString("status")),
                                rs.getDouble("total_amount")
                        ));
                    }
                }
            }

            return new Page<>(items, currentPage, size, totalItems);
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi tra cứu hóa đơn trên SQL Server: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsByProduct(String productId) {
        if (productId == null || productId.isBlank()) {
            return false;
        }
        String sql = "SELECT TOP 1 1 FROM invoice_details WHERE product_id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, productId.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kiểm tra sản phẩm trong hóa đơn: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsByStaff(String staffId) {
        if (staffId == null || staffId.isBlank()) {
            return false;
        }
        String sql = "SELECT TOP 1 1 FROM invoices WHERE staff_id = ?";
        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, staffId.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi kiểm tra nhân viên trong hóa đơn: " + e.getMessage(), e);
        }
    }

    @Override
    public String nextId(LocalDate date) {
        String prefix = "HD" + date.format(DATE_FMT) + "-";
        String sql = "SELECT id FROM invoices WHERE id LIKE ?";
        Set<String> existingIds = new HashSet<>();

        try (Connection conn = DBConnect.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, prefix + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    existingIds.add(rs.getString("id"));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi sinh mã hóa đơn tiếp theo: " + e.getMessage(), e);
        }

        int nextNumber = existingIds.size() + 1;
        String candidate = String.format("%s%04d", prefix, nextNumber);
        while (existingIds.contains(candidate)) {
            nextNumber++;
            candidate = String.format("%s%04d", prefix, nextNumber);
        }
        return candidate;
    }

    private static Invoice mapInvoiceHeader(ResultSet rs) throws SQLException {
        String id = rs.getString("id");
        String staffId = rs.getString("staff_id");
        LocalDateTime createdAt = rs.getTimestamp("invoice_date").toLocalDateTime();
        PaymentMethod method = PaymentMethod.valueOf(rs.getString("payment_method"));
        int discount = rs.getInt("discount_percent");
        InvoiceStatus status = InvoiceStatus.valueOf(rs.getString("status"));
        return new Invoice(id, staffId, createdAt, method, discount, status);
    }

    private static int bindParams(PreparedStatement ps, List<Object> params) throws SQLException {
        int idx = 1;
        for (Object p : params) {
            ps.setObject(idx++, p);
        }
        return idx;
    }

    private static void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
            }
        }
    }
}
