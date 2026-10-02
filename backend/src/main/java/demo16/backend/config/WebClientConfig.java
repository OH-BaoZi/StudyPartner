package demo16.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Value("${ai.deepseek.url}")
    private String apiUrl;

    @Value("${ai.deepseek.api-key}")
    private String apiKey;

    @Value("${ai.vision.url}")
    private String visionUrl;

    @Value("${ai.vision.api-key}")
    private String visionApiKey;

    @Value("${embedding.url}")
    private String embeddingUrl;

    @Value("${embedding.api-key}")
    private String embeddingApiKey;

    @Bean
    public WebClient.Builder webClientBuilder() {
        return WebClient.builder();
    }

    @Bean(name = "aiWebClient")
    public WebClient aiWebClient() {
        return WebClient.builder()
                .baseUrl(apiUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Bean(name = "visionWebClient")
    public WebClient visionWebClient() {
        return WebClient.builder()
                .baseUrl(visionUrl)
                .defaultHeader("Authorization", "Bearer " + visionApiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Bean(name = "embeddingWebClient")
    public WebClient embeddingWebClient() {
        return WebClient.builder()
                .baseUrl(embeddingUrl)
                .defaultHeader("Authorization", "Bearer " + embeddingApiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }
}