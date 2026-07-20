package com.caffeine.nabiz.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

// Stateless REST security. Form-login and browser CSRF protection live in the
// full-stack branch's nabiz-ui module;
// business authorization remains enforced here for every proxied request.
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Kampanya yazma REST ucu da yonetim islemidir.
                        .requestMatchers(HttpMethod.POST, "/campaigns").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/campaigns/**").hasRole("ADMIN")
                        // Yonetim ekranlari (siparisler, raporlar) yalnizca ADMIN.
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Admin userId ile hedef kullaniciyi secebilir; USER icin
                        // controller her zaman principal'daki kimligi kullanir.
                        .requestMatchers("/basket", "/basket/reserve").hasAnyRole("USER", "ADMIN")
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }

    // Seed ve login dogrulamasi ayni encoder'i kullanir. BCrypt: tuz iceren,
    // yavaslatilabilir standart parola hash'i.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
