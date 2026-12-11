package elmifdali.gatewayservice.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;

// Keycloak puts the realm roles in realm_access.roles: CLIENT becomes ROLE_CLIENT
final class KeycloakRoles {
    static final String CLIENT = "CLIENT";
    static final String ADVISOR = "CONSEILLER";

    private KeycloakRoles() {
    }

    static Collection<GrantedAuthority> of(Jwt jwt) {
        Object access = jwt.getClaim("realm_access");
        if (!(access instanceof Map<?, ?> map) || !(map.get("roles") instanceof Collection<?> roles)) return List.of();
        return roles.stream().map(String::valueOf).filter(role -> role.equals(CLIENT) || role.equals(ADVISOR))
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
    }
}
