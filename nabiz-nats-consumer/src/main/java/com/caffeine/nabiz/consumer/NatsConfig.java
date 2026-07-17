package com.caffeine.nabiz.consumer;

import io.nats.client.Connection;
import io.nats.client.Nats;
import io.nats.client.Options;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class NatsConfig {

    /**
     * NATS erisilemezken uygulama ayaga kalkabilmeli: baglanti kurulamazsa
     * client sonsuz reconnect dener, uygulama olmez. F5'in "NATS erisilemez
     * olsa bile" kisitinin tuketici tarafindaki karsiligi.
     */
    @Bean(destroyMethod = "close")
    public Connection natsConnection(NatsProperties props) throws Exception {
        Options options = Options.builder()
                .server(props.url())
                .maxReconnects(-1)
                .reconnectWait(Duration.ofSeconds(2))
                .connectionTimeout(Duration.ofSeconds(5))
                .build();
        return Nats.connectReconnectOnConnect(options);
    }

}
