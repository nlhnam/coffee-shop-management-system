package repository.file;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import exception.BusinessException;
import exception.NotFoundException;
import model.Criteria.InvoiceCriteria;
import model.Criteria.InvoiceSort;
import model.Criteria.InvoiceSummary;
import model.Invoice;
import model.InvoiceDetail;
import model.InvoiceStatus;
import model.Page;
import model.Product;
import model.ProductStatus;
import model.Staff;
import repository.Repositories.InvoiceRepository;
import repository.Repositories.ProductRepository;
import repository.Repositories.StaffRepository;

public class FileInvoiceRepository extends FileRepository<Invoice, String> implements InvoiceRepository {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ProductRepository productRepo;
    private final StaffRepository staffRepo;

    public FileInvoiceRepository(String filePath, ProductRepository productRepo, StaffRepository staffRepo) {
        super(filePath);
        this.productRepo = productRepo;
        this.staffRepo = staffRepo;
    }

    @Override
    public Optional<Invoice> findById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return super.findById(id.trim().toUpperCase());
    }

    @Override
    public boolean existsById(String id) {
        if (id == null) {
            return false;
        }
        return super.existsById(id.trim().toUpperCase());
    }

    @Override
    public void create(Invoice invoice) throws BusinessException, NotFoundException {
        if (invoice.getDetails().isEmpty()) {
            throw new BusinessException("Hóa đơn chưa có món nào");
        }
        if (existsById(invoice.getId())) {
            throw new BusinessException("Mã hóa đơn " + invoice.getId() + " đã tồn tại");
        }

        // Bước 1: Kiểm tra toàn bộ món trước khi thay đổi dữ liệu
        for (InvoiceDetail item : invoice.getDetails()) {
            Optional<Product> opt = productRepo.findById(item.getProductId());
            if (opt.isEmpty()) {
                throw new NotFoundException("sản phẩm", item.getProductId());
            }

            Product p = opt.get();
            if (p.getStatus() == ProductStatus.STOPPED) {
                throw new BusinessException("Sản phẩm " + p.getName() + " đã ngừng bán");
            }
            if (p.getStock() < item.getQuantity()) {
                throw new BusinessException("Không đủ hàng: " + p.getName() + " chỉ còn " + p.getStock());
            }
        }

        // Bước 2: Trừ tồn kho từng món (productRepo.update tự lưu products.dat) và lưu hóa đơn xuống invoices.dat
        for (InvoiceDetail item : invoice.getDetails()) {
            Product p = productRepo.findById(item.getProductId()).get();
            p.setStock(p.getStock() - item.getQuantity());
            productRepo.update(p);
        }
        data.put(invoice.getId().toUpperCase(), invoice);
        save();
    }

    @Override
    public void cancel(String id) throws BusinessException, NotFoundException {
        Optional<Invoice> opt = findById(id);
        if (opt.isEmpty()) {
            throw new NotFoundException("hóa đơn", id);
        }

        Invoice invoice = opt.get();
        if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new BusinessException("Hóa đơn " + invoice.getId() + " đã hủy trước đó");
        }

        // Cộng hoàn trả tồn kho cho từng món
        for (InvoiceDetail item : invoice.getDetails()) {
            Optional<Product> pOpt = productRepo.findById(item.getProductId());
            if (pOpt.isPresent()) {
                Product p = pOpt.get();
                p.setStock(p.getStock() + item.getQuantity());
                productRepo.update(p);
            }
        }

        invoice.setStatus(InvoiceStatus.CANCELLED);
        data.put(invoice.getId().toUpperCase(), invoice);
        save();
    }

    @Override
    public Page<InvoiceSummary> search(InvoiceCriteria criteria, int page, int size) {
        List<Invoice> matched = new ArrayList<>();

        for (Invoice inv : data.values()) {
            if (criteria != null) {
                if (criteria.from() != null && inv.getCreatedAt().toLocalDate().isBefore(criteria.from())) {
                    continue;
                }
                if (criteria.to() != null && inv.getCreatedAt().toLocalDate().isAfter(criteria.to())) {
                    continue;
                }
                if (criteria.staffId() != null && !criteria.staffId().isBlank()
                        && !inv.getStaffId().equalsIgnoreCase(criteria.staffId().trim())) {
                    continue;
                }
                if (criteria.status() != null && inv.getStatus() != criteria.status()) {
                    continue;
                }
                if (criteria.method() != null && inv.getPaymentMethod() != criteria.method()) {
                    continue;
                }
            }
            matched.add(inv);
        }

        InvoiceSort sort = (criteria != null && criteria.sort() != null) ? criteria.sort() : InvoiceSort.DATE_DESC;
        switch (sort) {
            case DATE_ASC -> matched.sort((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt()));
            case TOTAL_DESC -> matched.sort((a, b) -> Double.compare(b.total(), a.total()));
            case TOTAL_ASC -> matched.sort((a, b) -> Double.compare(a.total(), b.total()));
            case DATE_DESC -> matched.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));
        }

        List<InvoiceSummary> summaries = new ArrayList<>();
        for (Invoice inv : matched) {
            String staffName = inv.getStaffId();
            Optional<Staff> staffOpt = staffRepo.findById(inv.getStaffId());
            if (staffOpt.isPresent()) {
                staffName = staffOpt.get().getName();
            }
            summaries.add(new InvoiceSummary(
                    inv.getId(),
                    inv.getCreatedAt(),
                    staffName,
                    inv.getPaymentMethod(),
                    inv.getStatus(),
                    inv.total()
            ));
        }

        return Page.of(summaries, page, size);
    }

    @Override
    public boolean existsByProduct(String productId) {
        if (productId == null) {
            return false;
        }
        String code = productId.trim().toUpperCase();
        for (Invoice inv : data.values()) {
            for (InvoiceDetail item : inv.getDetails()) {
                if (item.getProductId().equalsIgnoreCase(code)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean existsByStaff(String staffId) {
        if (staffId == null) {
            return false;
        }
        String code = staffId.trim().toUpperCase();
        for (Invoice inv : data.values()) {
            if (inv.getStaffId().equalsIgnoreCase(code)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String nextId(LocalDate date) {
        String prefix = "HD" + date.format(DATE_FMT) + "-";
        int count = 0;
        for (String id : data.keySet()) {
            if (id.startsWith(prefix)) {
                count++;
            }
        }
        int nextNumber = count + 1;
        String newId = String.format("%s%04d", prefix, nextNumber);
        while (data.containsKey(newId)) {
            nextNumber++;
            newId = String.format("%s%04d", prefix, nextNumber);
        }
        return newId;
    }
}