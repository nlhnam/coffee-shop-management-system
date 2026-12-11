package annotation;

import java.util.Arrays;
import java.util.List;

public final class AuthorInspector {

    private AuthorInspector() {
    }

    public record AuthorInfo(
            String className,
            String name,
            String branch,
            String task
    ) {}

    public static List<AuthorInfo> inspect(Class<?>... classes) {
        if (classes == null) {
            return List.of();
        }
        return Arrays.stream(classes)
                .filter(c -> c != null && c.isAnnotationPresent(Author.class))
                .map(c -> {
                    Author a = c.getAnnotation(Author.class);
                    return new AuthorInfo(c.getName(), a.name(), a.branch(), a.task());
                })
                .toList();
    }

    public static void printAuthorTable(Class<?>... classes) {
        List<AuthorInfo> list = inspect(classes);
        System.out.println("\n=== THÔNG TIN TÁC GIẢ (REFLECTION @Author) ===");
        if (list.isEmpty()) {
            System.out.println("(Chưa có lớp nào gắn @Author)");
            return;
        }
        System.out.printf("%-30s | %-10s | %-22s | %s%n", "Lớp", "Thành viên", "Nhánh Git", "Nhiệm vụ");
        System.out.println("-".repeat(95));
        for (AuthorInfo info : list) {
            System.out.printf("%-30s | %-10s | %-22s | %s%n",
                    info.className(), info.name(), info.branch(), info.task());
        }
    }
}