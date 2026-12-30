package com.nebula.blog.admin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.zip.ZipFile;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** H2 creates a consistent online snapshot without copying an open MVStore file. */
@Component
@Profile("persistent")
@EnableScheduling
public class DatabaseBackup {
    private final JdbcTemplate jdbc;
    private final Path directory;

    public DatabaseBackup(JdbcTemplate jdbc, @Value("${nebula.backup.directory}") String path) {
        this.jdbc = jdbc;
        this.directory = Path.of(path).toAbsolutePath();
    }

    @Scheduled(cron = "${nebula.backup.cron:0 15 3 * * *}", zone = "Asia/Shanghai")
    public synchronized void backup() throws IOException {
        Files.createDirectories(directory);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path tmp = directory.resolve("online-" + stamp + ".partial");
        Path target = directory.resolve("online-" + stamp + ".zip");
        try {
            jdbc.execute("BACKUP TO '" + tmp.toString().replace("'", "''") + "'");
            try (ZipFile zip = new ZipFile(tmp.toFile())) {
                if (zip.stream().noneMatch(entry -> entry.getName().endsWith(".mv.db") && entry.getSize() > 0)) {
                    throw new IOException("H2 snapshot does not contain a database");
                }
            }
            Files.move(tmp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            LoggerFactory.getLogger(getClass()).info("Database backup completed: {}", target.getFileName());
            try (var files = Files.list(directory)) {
                var snapshots = files.filter(p -> p.getFileName().toString().matches("online-\\d{8}-\\d{6}-\\d{3}\\.zip"))
                        .sorted(java.util.Comparator.reverseOrder()).skip(14).toList();
                for (Path old : snapshots) Files.deleteIfExists(old);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
