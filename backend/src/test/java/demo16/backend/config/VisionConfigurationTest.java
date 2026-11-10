package demo16.backend.config;

import demo16.backend.ai.usage.AiUsageAudit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.*;

class VisionConfigurationTest {
    private ApplicationContextRunner context() {
        return new ApplicationContextRunner().withUserConfiguration(WebClientConfig.class)
                .withInitializer(context -> {
                    // 使用实际 YAML，但不让本机供应商密钥或覆盖配置进入测试。
                    context.getEnvironment().getPropertySources().remove("systemEnvironment");
                    var yaml = new YamlPropertiesFactoryBean();
                    yaml.setResources(new ClassPathResource("application.yml"));
                    context.getEnvironment().getPropertySources().addLast(
                            new PropertiesPropertySource("application.yml", yaml.getObject()));
                }).withPropertyValues("DEEPSEEK_API_KEY=unit-deepseek-key");
    }

    @Test void defaultsReuseDeepSeekKeyAndRecordActualVisionProvider() {
        context().run(context -> {
            assertNull(context.getStartupFailure());
            assertEquals("deepseek-flash", context.getEnvironment().getProperty("ai.deepseek.model"));
            assertEquals("deepseek-flash", context.getEnvironment().getProperty("ai.vision.model"));
            assertEquals("false", context.getEnvironment().getProperty("ai.vision.thinking-enabled"));
            WebClient client = context.getBean("visionWebClient", WebClient.class).mutate()
                    .exchangeFunction(request -> {
                        assertEquals("https://api.deepseek.com/chat/completions", request.url().toString());
                        assertEquals("Bearer unit-deepseek-key", request.headers().getFirst("Authorization"));
                        return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                    }).build();
            try (var audit = AiUsageAudit.open()) {
                client.post().uri("/chat/completions").retrieve().bodyToMono(String.class).block();
                assertEquals("deepseek", audit.snapshot().get(0).get("provider"));
                assertEquals("deepseek-flash", audit.snapshot().get(0).get("requestedModel"));
            }
        });
    }

    @Test void deepSeekV1BaseAndSeparateVisionKeyDoNotChangeChatCredentials() {
        context().withPropertyValues("VISION_API_URL=https://api.deepseek.com/v1/",
                "VISION_API_KEY=unit-vision-key").run(context -> {
            assertNull(context.getStartupFailure());
            WebClient vision = context.getBean("visionWebClient", WebClient.class).mutate()
                    .exchangeFunction(request -> {
                        assertEquals("https://api.deepseek.com/v1/chat/completions", request.url().toString());
                        assertEquals("Bearer unit-vision-key", request.headers().getFirst("Authorization"));
                        return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                    }).build();
            vision.post().uri("/chat/completions").retrieve().bodyToMono(String.class).block();
            WebClient chat = context.getBean("aiWebClient", WebClient.class).mutate()
                    .exchangeFunction(request -> {
                        assertEquals("https://api.deepseek.com/v1/chat/completions", request.url().toString());
                        assertEquals("Bearer unit-deepseek-key", request.headers().getFirst("Authorization"));
                        return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                    }).build();
            chat.post().uri("/v1/chat/completions").retrieve().bodyToMono(String.class).block();
        });
    }

    @Test void explicitVisionOverridesUseMatchingProviderUrlModelAndKey() {
        context().withPropertyValues("VISION_PROVIDER=zhipu",
                "VISION_API_URL=https://open.bigmodel.cn/api/paas/v4", "VISION_MODEL=glm-4.6v-flash",
                "VISION_API_KEY=unit-zhipu-key").run(context -> {
            assertNull(context.getStartupFailure());
            assertEquals("glm-4.6v-flash", context.getEnvironment().getProperty("ai.vision.model"));
            WebClient client = context.getBean("visionWebClient", WebClient.class).mutate()
                    .exchangeFunction(request -> {
                        assertEquals("https://open.bigmodel.cn/api/paas/v4/chat/completions", request.url().toString());
                        assertEquals("Bearer unit-zhipu-key", request.headers().getFirst("Authorization"));
                        return Mono.just(ClientResponse.create(HttpStatus.OK).body("{}").build());
                    }).build();
            try (var audit = AiUsageAudit.open()) {
                client.post().uri("/chat/completions").retrieve().bodyToMono(String.class).block();
                assertEquals("zhipu", audit.snapshot().get(0).get("provider"));
            }
        });
    }
}
