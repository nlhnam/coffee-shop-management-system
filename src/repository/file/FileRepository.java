package repository.file;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import annotation.Author;
import exception.DataAccessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Identifiable;
import repository.GenericRepository;
@Author(
        name = "Tín",
        branch = "feat/db-core",
        task = "Lưu trữ File .dat/.bak (FR-12, NFR-05), CSDL SQL Server & JDBC Core (FR-13)"
)

/**
 * Lớp nền lưu trữ file nhị phân (FR-12, NFR-05).
 * - Đọc Map<ID, T> từ file khi khởi tạo.
 * - File hỏng -> đổi tên sang .bak, làm rỗng dữ liệu, không làm sập ứng dụng.
 * - Mọi thao tác thay đổi dữ liệu đều gọi save() ở cuối.
 */
public abstract class FileRepository<T extends Identifiable<ID> & Serializable, ID>
        implements GenericRepository<T, ID> {

    protected final Path filePath;
    protected final Map<ID, T> data = new LinkedHashMap<>();

    public FileRepository(String path) {
        this.filePath = Paths.get(path);
        load();
    }

    /** Đọc dữ liệu từ file; nếu file hỏng thì sao lưu sang .bak. */
    @SuppressWarnings("unchecked")
    protected void load() {
        if (!Files.exists(filePath)) {
            return;
        }
        boolean broken = false;
        try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(filePath))) {
            Map<ID, T> loaded = (Map<ID, T>) in.readObject();
            data.clear();
            data.putAll(loaded);
        } catch (IOException | ClassNotFoundException | ClassCastException e) {
            data.clear();
            broken = true;
        }
        // Đóng stream xong mới đổi tên (tránh lỗi khóa file trên Windows)
        if (broken) {
            backupBrokenFile();
        }
    }

    private void backupBrokenFile() {
        Path backup = Paths.get(filePath.toString() + ".bak");
        try {
            Files.move(filePath, backup, StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[CANH BAO] Tep du lieu bi hong: " + filePath
                    + ". Da sao luu sang " + backup + " va khoi tao du lieu rong.");
        } catch (IOException ex) {
            System.out.println("[CANH BAO] Tep " + filePath
                    + " bi hong va khong the sao luu: " + ex.getMessage());
        }
    }

    /** Ghi toàn bộ dữ liệu xuống file. */
    protected void save() {
        try {
            Path parent = filePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(filePath))) {
                out.writeObject(data);
            }
        } catch (IOException e) {
            throw new DataAccessException("Khong the ghi tep " + filePath + ": " + e.getMessage(), e);
        }
    }

    // ===== CRUD =====

    @Override
    public List<T> findAll() {
        return new ArrayList<>(data.values());
    }

    @Override
    public Optional<T> findById(ID id) {
        return Optional.ofNullable(data.get(id));
    }

    @Override
    public boolean existsById(ID id) {
        return data.containsKey(id);
    }

    @Override
    public void insert(T entity) throws DuplicateIdException {
        if (data.containsKey(entity.getId())) {
            throw new DuplicateIdException(entity.getClass().getSimpleName(), entity.getId());
        }
        data.put(entity.getId(), entity);
        save();
    }

    @Override
    public boolean update(T entity) throws NotFoundException {
        if (!data.containsKey(entity.getId())) {
            throw new NotFoundException(entity.getClass().getSimpleName(), entity.getId());
        }
        data.put(entity.getId(), entity);
        save();
        return true;
    }

    @Override
    public boolean deleteById(ID id) throws NotFoundException {
        if (data.remove(id) == null) {
            throw new NotFoundException("đối tượng", id);
        }
        save();
        return true;
    }
}