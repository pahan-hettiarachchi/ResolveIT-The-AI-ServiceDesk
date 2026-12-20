package com.resolveit;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Set;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AiClient {
    private final ObjectMapper mapper;
    private final String url;
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2)).build();

    public AiClient(ObjectMapper mapper, @Value("${app.ai.url}") String url) {
        this.mapper = mapper;
        this.url = url;
    }

    public record Result(String category, String source) {}
    record Input(String text) {}

    public Result classify(String text) {
        try {
            var request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(3))
                .header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                    mapper.writeValueAsString(new Input(text)))).build();
            var response = client.send(request,HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                String category = mapper.readTree(response.body())
                    .path("category").asText();
                if (Set.of("NETWORK","HARDWARE","SOFTWARE","ACCESS","SECURITY",
                    "OTHER").contains(category))
                    return new Result(category,"ML");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Continue with a safe default when AI is unavailable.
        }
        return new Result("OTHER","FALLBACK");
    }
}
