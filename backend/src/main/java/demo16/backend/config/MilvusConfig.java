package demo16.backend.config;

import io.milvus.client.MilvusServiceClient;
import io.milvus.param.ConnectParam;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Data
@Slf4j
@Configuration
@ConfigurationProperties(prefix = "milvus")
@ConditionalOnProperty(name = "milvus.auto-init", havingValue = "true")
public class MilvusConfig {

    private String host = "localhost";
    private Integer port = 19530;
    private String database = "default";

    @Bean
    public MilvusServiceClient milvusClient() {
        log.info("初始化Milvus连接: {}:{}. database: {}", host, port, database);
        
        ConnectParam connectParam = ConnectParam.newBuilder()
                .withHost(host)
                .withPort(port)
                .withDatabaseName(database)
                .build();

        return new MilvusServiceClient(connectParam);
    }
}
