package com.signal;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {
  @Bean
  PasswordEncoder passwords() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  UserDetailsService users(JdbcTemplate db) {
    return username -> {
      String identity = Json.hash(username.toLowerCase(Locale.ROOT));
      int attempts =
          db.queryForObject(
              "insert into login_attempts(identity_hash,attempts,window_start) values(?,1,now()) on conflict(identity_hash) do update set attempts=case when login_attempts.window_start<now()-interval '15 minutes' then 1 else login_attempts.attempts+1 end,window_start=case when login_attempts.window_start<now()-interval '15 minutes' then now() else login_attempts.window_start end returning attempts",
              Integer.class,
              identity);
      if (attempts > 10) throw new UsernameNotFoundException("Login temporarily unavailable");
      var users =
          db.query(
              "select email,password_hash,role from signal_users where email=?",
              (r, n) ->
                  User.withUsername(r.getString(1))
                      .password(r.getString(2))
                      .roles(r.getString(3))
                      .build(),
              username.toLowerCase(Locale.ROOT));
      if (users.isEmpty()) throw new UsernameNotFoundException("Invalid account or password");
      return users.getFirst();
    };
  }

  @Bean
  SecurityFilterChain security(
      HttpSecurity http,
      JdbcTemplate db,
      Settings settings,
      @Value("${server.servlet.session.cookie.secure}") boolean secureCookies,
      @Value("${spring.datasource.password}") String databasePassword)
      throws Exception {
    if (settings.mode().equals("production") && !secureCookies)
      throw new IllegalStateException("Production requires secure session cookies");
    if (settings.mode().equals("production")
        && (databasePassword.isBlank() || databasePassword.equals("signal-local-only")))
      throw new IllegalStateException("Production requires an explicit database password");
    http.authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        "/assets/**",
                        "/login",
                        "/error",
                        "/actuator/health/liveness",
                        "/actuator/health/readiness")
                    .permitAll()
                    .requestMatchers("/admin/**", "/actuator/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated())
        .formLogin(
            f ->
                f.loginPage("/login")
                    .successHandler(
                        (request, response, authentication) -> {
                          db.update(
                              "delete from login_attempts where identity_hash=?",
                              Json.hash(authentication.getName()));
                          response.sendRedirect("/");
                        })
                    .failureUrl("/login?error")
                    .permitAll())
        .logout(l -> l.logoutSuccessUrl("/login?logout"))
        .headers(
            h ->
                h.contentSecurityPolicy(
                    c ->
                        c.policyDirectives(
                            "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")))
        .exceptionHandling(
            e ->
                e.defaultAuthenticationEntryPointFor(
                        (request, response, exception) -> {
                          response.setStatus(401);
                          response.setContentType("application/problem+json");
                          response
                              .getWriter()
                              .write(
                                  "{\"status\":401,\"code\":\"AUTHENTICATION_REQUIRED\",\"message\":\"Sign in again to continue.\",\"retryable\":false,\"correlationId\":\""
                                      + request.getAttribute("correlationId")
                                      + "\",\"validation\":[]}");
                        },
                        r -> r.getRequestURI().startsWith("/api/"))
                    .accessDeniedHandler(
                        (request, response, exception) -> {
                          response.setStatus(403);
                          response.setContentType("application/problem+json");
                          response
                              .getWriter()
                              .write(
                                  "{\"status\":403,\"code\":\"ACCESS_DENIED\",\"message\":\"Access denied or CSRF token missing. Reload the page and try again.\",\"correlationId\":\""
                                      + request.getAttribute("correlationId")
                                      + "\",\"retryable\":false,\"validation\":[]}");
                        }));
    return http.build();
  }
}
