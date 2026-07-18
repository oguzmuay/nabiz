package com.caffeine.nabiz.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

// Demo arayuzu icin basit form-login security (Karar 15). Prod-grade JWT/authz,
// rate limiting hala kapsam disi (LIMITATIONS §7).
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // Login sayfasi ve statik varliklar herkese acik olmali;
                        // aksi halde login'e ulasmadan redirect dongusune girilir.
                        .requestMatchers("/login", "/css/**").permitAll()
                        // Yonetim ekranlari (siparisler, raporlar) yalnizca ADMIN.
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        // Kalan her sey (kampanya/sepet ekranlari, REST iskeleti) giris ister.
                        .anyRequest().authenticated())
                // Ozel login sayfasi; basarili giris kampanya vitrinine yonlendirir.
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/ui/campaigns", true)
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"));
        // CSRF bilincli olarak ACIK birakildi: tum form post'lari Thymeleaf uzerinden
        // token tasir. Kapatmak, form-tabanli bu arayuzde gereksiz bir zafiyet acardi.
        return http.build();
    }

    // Seed ve login dogrulamasi ayni encoder'i kullanir. BCrypt: tuz iceren,
    // yavaslatilabilir standart parola hash'i.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
