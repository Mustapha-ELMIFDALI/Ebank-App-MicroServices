package elmifdali.creditservice.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import static elmifdali.creditservice.security.KeycloakRoles.ADVISOR;
import static elmifdali.creditservice.security.KeycloakRoles.BOT;
import static elmifdali.creditservice.security.KeycloakRoles.CLIENT;

// The service checks the Keycloak token itself: being behind the gateway is not a permission
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/credits").hasRole(CLIENT)
                        .requestMatchers(HttpMethod.GET, "/credits/mine").hasRole(CLIENT)
                        .requestMatchers(HttpMethod.GET, "/credits", "/credits/stats").hasRole(ADVISOR)
                        .requestMatchers(HttpMethod.POST, "/credits/*/decision", "/credits/*/events/replay").hasRole(ADVISOR)
                        .requestMatchers(HttpMethod.POST, "/telegram/link-code", "/telegram/unlink").hasRole(CLIENT)
                        .requestMatchers(HttpMethod.GET, "/telegram/link").hasRole(CLIENT)
                        // the MCP tools: only the bot, which passes the Telegram sender id it received
                        .requestMatchers("/mcp", "/mcp/**").hasRole(BOT)
                        // the owner or an advisor, checked in CreditService
                        .requestMatchers(HttpMethod.GET, "/credits/*").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(new KeycloakRoles())))
                .build();
    }
}
