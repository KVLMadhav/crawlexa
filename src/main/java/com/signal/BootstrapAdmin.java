package com.signal;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the first account from private deployment configuration, never resets existing accounts.
 */
@Component
public class BootstrapAdmin implements ApplicationRunner {
  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final PasswordEncoder passwords;
  private final Environment environment;

  public BootstrapAdmin(
      JdbcTemplate db, TransactionTemplate tx, PasswordEncoder passwords, Environment environment) {
    this.db = db;
    this.tx = tx;
    this.passwords = passwords;
    this.environment = environment;
  }

  @Override
  public void run(ApplicationArguments args) throws Exception {
    // The interactive account command remains independent of first-start configuration.
    if (args.containsOption("signal.create-user")) return;
    if (db.queryForObject("select count(*) from signal_users", Long.class) > 0) return;
    String email = environment.getProperty("crawlexa.bootstrap.email", "");
    String password = environment.getProperty("crawlexa.bootstrap.password", "");
    String passwordFile = environment.getProperty("crawlexa.bootstrap.password-file", "");
    if (!passwordFile.isBlank()) {
      Path path = Path.of(passwordFile);
      if (Files.size(path) > 1024)
        throw new IllegalStateException("The first-account password file is too large.");
      password = Files.readString(path, StandardCharsets.UTF_8).replaceFirst("\\R\\z", "");
    }
    createFirstAccount(email, password);
  }

  boolean createFirstAccount(String email, String password) {
    return Boolean.TRUE.equals(
        tx.execute(
            status -> {
              // Multiple web replicas may start together. Only one can create the first owner.
              db.execute("select pg_advisory_xact_lock(741923681)");
              if (db.queryForObject("select count(*) from signal_users", Long.class) > 0)
                return false;
              if (email.isBlank() && password.isBlank()) return false;
              String identity = email.strip().toLowerCase(Locale.ROOT);
              if (identity.length() > 254 || !identity.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
                throw new IllegalStateException(
                    "Set a valid CRAWLEXA_ADMIN_EMAIL for the first account.");
              if (password.length() < 12
                  || password.getBytes(StandardCharsets.UTF_8).length > 72
                  || password.contains("\n")
                  || password.contains("\r"))
                throw new IllegalStateException(
                    "Set a first-account password of at least 12 characters and at most 72 UTF-8 bytes.");
              db.update(
                  "insert into signal_users(id,email,password_hash,role) values(?,?,?,'ADMIN')",
                  UUID.randomUUID(),
                  identity,
                  passwords.encode(password));
              return true;
            }));
  }
}
