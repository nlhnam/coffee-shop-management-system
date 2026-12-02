package repository.file;

import model.Category;
import repository.Repositories;

public class FileCategoryRepository
        extends FileRepository<Category, String>
        implements Repositories.CategoryRepository {

    public FileCategoryRepository(String filePath) {
        super(filePath);
    }
}