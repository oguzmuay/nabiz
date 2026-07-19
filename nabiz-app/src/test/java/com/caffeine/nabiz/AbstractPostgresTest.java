package com.caffeine.nabiz;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

// T0.7: PostgreSQL Testcontainers kurulumunun tek yeri. Kosullu atomic update,
// partial unique index ve upsert davranislari H2'de dogrulanamadigi icin PostgreSQL
// testleri gercek container'a karsi kosar. disabledWithoutDocker=true: Docker yoksa
// alt sinif testleri SKIP olur, patlamaz. @Testcontainers @Inherited oldugu icin alt
// siniflarin annotasyonu tekrar etmesi gerekmez; yalnizca `extends AbstractPostgresTest`.
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractPostgresTest {

    // Suite birden cok cache'lenmis Spring context'i (dolayisiyla Hikari pool'u)
    // ve 100-thread flagship testinin 50 baglantilik pool'unu ayni DB'de tutar.
    // PostgreSQL'in default 100 client siniri bu test topolojisi icin yetersizdir.
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withCommand("postgres", "-c", "max_connections=300");

    static {
        // Spring test context'leri siniflar arasinda cache'lenir. Container'i JUnit
        // yonetirse her sinif sonunda durur ve yeni portla baslar; cache'lenmis
        // datasource ise eski porta bakar. JVM-scope singleton portu sabit tutar.
        if (DockerClientFactory.instance().isDockerAvailable()) {
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
