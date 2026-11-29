package com.signal;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class DatabaseConfigurationTest {
  private MockEnvironment configuration() throws Exception {
    var environment = new MockEnvironment();
    for (var source :
        new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yml")))
      environment.getPropertySources().addLast(source);
    return environment;
  }

  @Test
  void databaseDefaultsRemainCompatibleWithThePreparedLocalInstallation() throws Exception {
    assertThat(configuration().getProperty("spring.datasource.url"))
        .isEqualTo("jdbc:postgresql://127.0.0.1:55436/signal_java");
  }

  @Test
  void hostedDatabaseFieldsResolveAndAnExplicitJdbcUrlTakesPrecedence() throws Exception {
    var environment =
        configuration()
            .withProperty("DATABASE_HOST", "database.internal")
            .withProperty("DATABASE_PORT", "5432")
            .withProperty("DATABASE_NAME", "crawlexa");
    assertThat(environment.getProperty("spring.datasource.url"))
        .isEqualTo("jdbc:postgresql://database.internal:5432/crawlexa");
    environment.withProperty("DATABASE_URL", "jdbc:postgresql://other.internal:5433/other");
    assertThat(environment.getProperty("spring.datasource.url"))
        .isEqualTo("jdbc:postgresql://other.internal:5433/other");
  }
}
