package com.signal;

import java.util.*;
import org.springframework.boot.*;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class UserCommand implements ApplicationRunner {
  private final Audits audits;
  private final PasswordEncoder encoder;
  private final ConfigurableApplicationContext context;

  public UserCommand(
      Audits audits, PasswordEncoder encoder, ConfigurableApplicationContext context) {
    this.audits = audits;
    this.encoder = encoder;
    this.context = context;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!args.containsOption("signal.create-user")) return;
    String email = args.getOptionValues("signal.create-user").getFirst().toLowerCase(Locale.ROOT);
    if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
      throw Failure.invalid("A valid email is required.");
    char[] password;
    if (System.console() != null)
      password = System.console().readPassword("New password (12+ characters): ");
    else {
      System.out.println(
          "Read password from stdin (no echo protection in redirected shells). Use the documented PowerShell helper for private input.");
      password = new Scanner(System.in).nextLine().toCharArray();
    }
    try {
      if (password.length < 12 || password.length > 72)
        throw Failure.invalid("Password must be 12–72 characters.");
      String role = args.containsOption("signal.member") ? "MEMBER" : "ADMIN";
      audits.db.update(
          "insert into signal_users(id,email,password_hash,role) values(?,?,?,?)",
          UUID.randomUUID(),
          email,
          encoder.encode(new String(password)),
          role);
      System.out.println("User created with role " + role + ". No public registration is enabled.");
    } finally {
      Arrays.fill(password, '\0');
      context.close();
    }
  }
}
