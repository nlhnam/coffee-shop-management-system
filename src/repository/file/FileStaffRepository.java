package repository.file;

import model.Staff;
import repository.Repositories.StaffRepository;

public class FileStaffRepository extends FileRepository<Staff, String> implements StaffRepository {

    public FileStaffRepository(String filePath) {
        super(filePath);
    }
}