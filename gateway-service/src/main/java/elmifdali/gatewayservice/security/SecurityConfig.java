package elmifdali.gatewayservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

import static elmifdali.gatewayservice.security.KeycloakRoles.ADVISOR;
import static elmifdali.gatewayservice.security.KeycloakRoles.CLIENT;

// Closed by default. Dynamic routing would otherwise publish every internal path (/mcp, H2 console, actuator).
// The tokens come from Keycloak; credit-service and notification-service check them again with the same roles.
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${gateway.allowed-origins}") List<String> origins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        JwtAuthenticationConverter roles = new JwtAuthenticationConverter();
        roles.setJwtGrantedAuthoritiesConverter(KeycloakRoles::of);
        return http
                .cors(cors -> {})
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .authorizeExchange(routes -> routes
                        .pathMatchers(HttpMethod.OPTIONS).permitAll()
                        .pathMatchers(HttpMethod.GET, "/actuator/health",
                                "/CUSTOMER-SERVICE/actuator/health", "/EBANK-SERVICE/actuator/health", "/EBANK-BOT/actuator/health",
                                "/CREDIT-SERVICE/actuator/health", "/NOTIFICATION-SERVICE/actuator/health").permitAll()
                        .pathMatchers(HttpMethod.GET, "/CUSTOMER-SERVICE/customers", "/CUSTOMER-SERVICE/customers/*",
                                "/EBANK-SERVICE/accounts", "/EBANK-SERVICE/accounts/*",
                                "/EBANK-BOT/chat", "/EBANK-BOT/chatStream").authenticated()
                        .pathMatchers(HttpMethod.POST, "/CUSTOMER-SERVICE/customers", "/EBANK-SERVICE/accounts").authenticated()
                        // credit requests: a client submits and reads their own, an advisor reads and decides all of them
                        .pathMatchers(HttpMethod.POST, "/CREDIT-SERVICE/credits").hasRole(CLIENT)
                        .pathMatchers(HttpMethod.GET, "/CREDIT-SERVICE/credits/mine").hasRole(CLIENT)
                        .pathMatchers(HttpMethod.GET, "/CREDIT-SERVICE/credits", "/CREDIT-SERVICE/credits/stats").hasRole(ADVISOR)
                        .pathMatchers(HttpMethod.POST, "/CREDIT-SERVICE/credits/*/decision", "/CREDIT-SERVICE/credits/*/events/replay").hasRole(ADVISOR)
                        .pathMatchers(HttpMethod.GET, "/CREDIT-SERVICE/credits/*").authenticated()
                        // Telegram linking, from the client's own Angular session. The bot does not use the gateway
                        .pathMatchers(HttpMethod.POST, "/CREDIT-SERVICE/telegram/link-code", "/CREDIT-SERVICE/telegram/unlink").hasRole(CLIENT)
                        .pathMatchers(HttpMethod.GET, "/CREDIT-SERVICE/telegram/link").hasRole(CLIENT)
                        .pathMatchers(HttpMethod.GET, "/NOTIFICATION-SERVICE/notifications/mine").hasRole(CLIENT)
                        .pathMatchers(HttpMethod.POST, "/NOTIFICATION-SERVICE/notifications/*/seen").hasRole(CLIENT)
                        .anyExchange().denyAll())
                .oauth2ResourceServer(server -> server.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(roles))))
                .build();
    }
}
