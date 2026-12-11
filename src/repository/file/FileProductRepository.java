
package repository.file;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import annotation.Author;
import exception.NotFoundException;
import model.Criteria.ProductCriteria;
import model.Page;
import model.Product;
import repository.Repositories;
@Author(
        name = "Thiện",
        branch = "feat/catalog",
        task = "Quản lý Danh mục & Sản phẩm (FR-01, FR-02), Nhập kho lô (FR-07)"
)
public class FileProductRepository
        extends FileRepository<Product, String>
        implements Repositories.ProductRepository {

    public FileProductRepository(String filePath) {
        super(filePath);
    }

    // Tìm kiếm sản phẩm và phân trang
    @Override
    public Page<Product> search(ProductCriteria criteria, int page, int size) {
        List<Product> filtered = data.values().stream()
                .filter(p -> criteria == null
                        || criteria.matchesKeyword(p.getName(), p.getId()))
                .filter(p -> criteria == null
                        || criteria.categoryId() == null
                        || criteria.categoryId().isBlank()
                        || p.getCategoryId().equalsIgnoreCase(criteria.categoryId().trim()))
                .filter(p -> criteria == null
                        || criteria.minPrice() == null
                        || p.getPrice() >= criteria.minPrice())
                .filter(p -> criteria == null
                        || criteria.maxPrice() == null
                        || p.getPrice() <= criteria.maxPrice())
                .filter(p -> criteria == null
                        || criteria.status() == null
                        || p.getStatus() == criteria.status())
                .filter(p -> criteria == null
                        || !criteria.lowStockOnly()
                        || p.getStock() < 10)
                .collect(Collectors.toList());

        return Page.of(filtered, page, size);
    }

    // Tìm tất cả sản phẩm thuộc một danh mục
    @Override
    public List<Product> findByCategory(String categoryId) {
        if (categoryId == null) {
            return List.of();
        }

        String cleanCatId = categoryId.trim().toUpperCase();

        return data.values().stream()
                .filter(p -> p.getCategoryId().equalsIgnoreCase(cleanCatId))
                .collect(Collectors.toList());
    }

    // Nhập kho nhiều sản phẩm
    @Override
    public void addStock(Map<String, Integer> quantities) throws NotFoundException {
        if (quantities == null) {
            throw new IllegalArgumentException("Danh sách nhập kho không được null");
        }

        // Bước 1: Chuẩn hóa và kiểm tra toàn bộ dữ liệu
        Map<String, Integer> validated = new LinkedHashMap<>();

        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            String id = entry.getKey() == null
                    ? null
                    : entry.getKey().trim().toUpperCase();

            Integer quantity = entry.getValue();

            if (id == null || id.isEmpty() || !data.containsKey(id)) {
                throw new NotFoundException("sản phẩm", entry.getKey());
            }

            if (quantity == null || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Số lượng nhập phải lớn hơn 0: " + id);
            }

            // Gộp các mã trùng nhau sau khi chuẩn hóa
            validated.merge(id, quantity, Math::addExact);
        }

        // Bước 2: Tính trước tồn kho mới, chưa thay đổi Product
        Map<String, Integer> newStocks = new LinkedHashMap<>();

        for (Map.Entry<String, Integer> entry : validated.entrySet()) {
            Product product = data.get(entry.getKey());

            int newStock = Math.addExact(
                    product.getStock(),
                    entry.getValue()
            );

            newStocks.put(entry.getKey(), newStock);
        }

        // Bước 3: Tất cả hợp lệ mới cập nhật sản phẩm
        for (Map.Entry<String, Integer> entry : newStocks.entrySet()) {
            Product product = data.get(entry.getKey());
            product.setStock(entry.getValue());
        }

        // Bước 4: Ghi dữ liệu xuống file một lần
        if (!newStocks.isEmpty()) {
            save();
        }
    }
}
