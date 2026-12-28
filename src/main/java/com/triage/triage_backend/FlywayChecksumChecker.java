
package com.triage.triage_backend;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;

public class FlywayChecksumChecker {

    public static void main(String[] args) {

        String url = "jdbc:postgresql://localhost:5433/health_care";
        String username = "postgres"; // Thay bằng username thực tế
        String password = "1"; // Thay bằng mật khẩu

        Flyway flyway = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/migration")
                .load();

        MigrationInfo[] migrations = flyway.info().all();

        System.out.println("===== FLYWAY CHECKSUM =====");

        for (MigrationInfo migration : migrations) {

            String version = migration.getVersion() == null
                    ? "N/A"
                    : migration.getVersion().toString();

            System.out.println("--------------------------------");
            System.out.println("Version: " + version);
            System.out.println("File: " + migration.getScript());
            System.out.println("Checksum: " + migration.getChecksum());
            System.out.println("State: " + migration.getState());
        }
    }
}
