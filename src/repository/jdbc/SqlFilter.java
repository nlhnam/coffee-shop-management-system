package repository.jdbc;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import annotation.Author;
@Author(
        name = "Tín",
        branch = "feat/db-core",
        task = "Lưu trữ File .dat/.bak (FR-12, NFR-05), CSDL SQL Server & JDBC Core (FR-13)"
)

/**
 * Dung menh de WHERE dong mot cach an toan (NFR-02).
 *
 * Quy tac: phan dieu kien (condition) chi la chuoi co dinh viet trong code,
 * moi gia tri nguoi dung nhap deu di qua dau '?' va duoc gan bang PreparedStatement.
 *
 * Vi du:
 *   SqlFilter f = new SqlFilter()
 *       .like("name", keyword)
 *       .and("category_id = ?", categoryId)
 *       .andIf(minPrice != null, "price >= ?", minPrice);
 *   String sql = "SELECT * FROM products" + f.whereClause() + " ORDER BY id";
 *   try (PreparedStatement ps = conn.prepareStatement(sql)) {
 *       f.bind(ps);
 *       ...
 *   }
 */
public final class SqlFilter {

    private final List<String> conditions = new ArrayList<>();
    private final List<Object> params = new ArrayList<>();

    /** Them dieu kien AND, kem cac gia tri tuong ung voi tung dau '?'. */
    public SqlFilter and(String condition, Object... values) {
        conditions.add("(" + condition + ")");
        Collections.addAll(params, values);
        return this;
    }

    /** Chi them dieu kien khi enabled = true (tien cho tieu chi tuy chon). */
    public SqlFilter andIf(boolean enabled, String condition, Object... values) {
        return enabled ? and(condition, values) : this;
    }

    /** Tim kiem chua tu khoa (LIKE %kw%), tu dong thoat ky tu dac biet % _ [ \ . */
    public SqlFilter like(String column, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return this;
        }
        String escaped = keyword.trim()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
                .replace("[", "\\[");
        return and(column + " LIKE ? ESCAPE '\\'", "%" + escaped + "%");
    }

    /** Chuoi " WHERE ..." hoac chuoi rong neu chua co dieu kien nao. */
    public String whereClause() {
        if (conditions.isEmpty()) {
            return "";
        }
        return " WHERE " + String.join(" AND ", conditions);
    }

    public List<Object> getParams() {
        return Collections.unmodifiableList(params);
    }

    /** Gan tham so tu vi tri 1; tra ve vi tri ke tiep de gan them (vd OFFSET/FETCH). */
    public int bind(PreparedStatement ps) throws SQLException {
        return bind(ps, 1);
    }

    public int bind(PreparedStatement ps, int startIndex) throws SQLException {
        int index = startIndex;
        for (Object p : params) {
            ps.setObject(index++, p);
        }
        return index;
    }
}