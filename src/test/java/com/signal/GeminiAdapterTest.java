package com.signal;

import static org.assertj.core.api.Assertions.*;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import okhttp3.mockwebserver.*;
import org.junit.jupiter.api.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;

class GeminiAdapterTest {
  @Test
  void rateLimitedSdkAndSpringLayersMakeExactlyOneAttempt() throws Exception {
    try (var server = new MockWebServer()) {
      server.start();
      server.enqueue(
          new MockResponse()
              .setResponseCode(429)
              .setHeader("Content-Type", "application/json")
              .setBody(
                  "{\"error\":{\"code\":429,\"status\":\"RESOURCE_EXHAUSTED\",\"message\":\"Fixture quota\"}}"));
      var client =
          Client.builder()
              .apiKey("fixture-key-only")
              .httpOptions(
                  HttpOptions.builder()
                      .baseUrl(server.url("/").toString())
                      .timeout(2000)
                      .retryOptions(HttpRetryOptions.builder().attempts(1).build())
                      .build())
              .build();
      var model =
          GeminiProvider.configuredModel(
              client,
              Fixtures.settings(),
              new BeanOutputConverter<>(Domain.Advice.class).getJsonSchema());
      try {
        assertThatThrownBy(
                () ->
                    ChatClient.create(model)
                        .prompt()
                        .user("Fixture findings only")
                        .call()
                        .chatResponse())
            .isInstanceOf(RuntimeException.class);
        assertThat(server.getRequestCount()).isEqualTo(1);
      } finally {
        model.destroy();
      }
    }
  }

  @Test
  void supportedSpringModelReadsStructuredTextAndProviderUsage() throws Exception {
    try (var server = new MockWebServer()) {
      server.start();
      String text =
          "{\"actions\":[{\"priority\":2,\"title\":\"Review metadata\",\"why\":\"Clear snippets help readers\",\"nextStep\":\"Open the saved evidence\",\"findingIds\":[\"F1-fixture\"]}]}";
      String body =
          "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
              + Fixtures.JSON.write(text)
              + "}],\"role\":\"model\"},\"finishReason\":\"STOP\",\"index\":0}],\"usageMetadata\":{\"promptTokenCount\":10,\"candidatesTokenCount\":5,\"totalTokenCount\":15},\"modelVersion\":\"gemini-3.1-flash-lite\"}";
      server.enqueue(
          new MockResponse().setHeader("Content-Type", "application/json").setBody(body));
      var client =
          Client.builder()
              .apiKey("fixture-key-only")
              .httpOptions(
                  HttpOptions.builder()
                      .baseUrl(server.url("/").toString())
                      .timeout(2000)
                      .retryOptions(HttpRetryOptions.builder().attempts(1).build())
                      .build())
              .build();
      var converter = new BeanOutputConverter<>(Domain.Advice.class);
      var model =
          GeminiProvider.configuredModel(client, Fixtures.settings(), converter.getJsonSchema());
      try {
        var response =
            ChatClient.create(model).prompt().user("Measured fixture").call().chatResponse();
        assertThat(response).isNotNull();
        assertThat(converter.convert(response.getResult().getOutput().getText()).actions())
            .hasSize(1);
        assertThat(response.getMetadata().getUsage().getTotalTokens()).isEqualTo(15);
        var request = server.takeRequest();
        assertThat(request.getBody().readUtf8())
            .contains("responseJsonSchema")
            .doesNotContain("googleSearch");
      } finally {
        model.destroy();
      }
    }
  }
}
