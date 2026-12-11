package service;

import annotation.Author;
import exception.BusinessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Category;
import model.Invoice;
import model.Product;
import model.Staff;
import repository.Repositories.CategoryRepository;
import repository.Repositories.InvoiceRepository;
import repository.Repositories.ProductRepository;
import repository.Repositories.StaffRepository;
@Author(
        name = "Nam",
        branch = "feat/sales",
        task = "Kiến trúc hệ thống, Bán hàng/Hủy đơn (FR-05, FR-06), Di trú dữ liệu (FR-14)"
)

public class MigrationService {

    public record MigrationReport(int categories, int staff, int products, int invoices) {
        public int totalMigrated() {
            return categories + staff + products + invoices;
        }

        @Override
        public String toString() {
            return String.format(
                    "Đã đồng bộ sang SQL Server: %d danh mục, %d nhân viên, %d sản phẩm, %d hóa đơn.",
                    categories, staff, products, invoices
            );
        }
    }

    public MigrationReport migrate(
            CategoryRepository srcCat,
            StaffRepository srcStaff,
            ProductRepository srcProd,
            InvoiceRepository srcInv,
            CategoryRepository dstCat,
            StaffRepository dstStaff,
            ProductRepository dstProd,
            InvoiceRepository dstInv
    ) throws DuplicateIdException, BusinessException, NotFoundException {
        int catCount = 0;
        int staffCount = 0;
        int prodCount = 0;
        int invCount = 0;

        // 1. Danh mục (bảng cha)
        for (Category c : srcCat.findAll()) {
            if (!dstCat.existsById(c.getId())) {
                dstCat.insert(c);
                catCount++;
            }
        }

        // 2. Nhân viên (bảng cha)
        for (Staff s : srcStaff.findAll()) {
            if (!dstStaff.existsById(s.getId())) {
                dstStaff.insert(s);
                staffCount++;
            }
        }

        // 3. Sản phẩm (phụ thuộc categories)
        for (Product p : srcProd.findAll()) {
            if (!dstProd.existsById(p.getId())) {
                dstProd.insert(p);
                prodCount++;
            }
        }

        // 4. Hóa đơn & Chi tiết hóa đơn (phụ thuộc staff & products, giữ nguyên tồn kho hiện tại)
        for (Invoice inv : srcInv.findAll()) {
            if (!dstInv.existsById(inv.getId())) {
                dstInv.insert(inv);
                invCount++;
            }
        }

        return new MigrationReport(catCount, staffCount, prodCount, invCount);
    }
}
