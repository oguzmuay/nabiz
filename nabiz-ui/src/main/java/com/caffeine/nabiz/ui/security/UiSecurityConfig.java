package com.caffeine.nabiz.ui.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class UiSecurityConfig {

    @Bean
    SecurityFilterChain uiSecurityFilterChain(
            HttpSecurity http,
            BackendAuthenticationProvider authenticationProvider) throws Exception {
        http
                .authenticationProvider(authenticationProvider)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/css/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/campaigns").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/campaigns/**").hasRole("ADMIN")
                        .requestMatchers("/admin/**", "/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/basket", "/basket/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/ui/basket").hasRole("USER")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/ui/campaigns", true)
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"));
        return http.build();
    }
}
