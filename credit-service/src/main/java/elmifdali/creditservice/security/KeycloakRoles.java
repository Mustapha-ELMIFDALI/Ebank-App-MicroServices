package elmifdali.creditservice.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.List;
import java.util.Map;

// Keycloak puts the realm roles in realm_access.roles: CLIENT becomes ROLE_CLIENT
public class KeycloakRoles implements Converter<Jwt, AbstractAuthenticationToken> {
    public static final String CLIENT = "CLIENT";
    public static final String ADVISOR = "CONSEILLER";
    // realm role of the ebank-bot service account, the only caller of /mcp
    public static final String BOT = "EBANK_BOT";

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        return new JwtAuthenticationToken(jwt, authorities(jwt), jwt.getSubject());
    }

    static Collection<GrantedAuthority> authorities(Jwt jwt) {
        Object access = jwt.getClaim("realm_access");
        if (!(access instanceof Map<?, ?> map) || !(map.get("roles") instanceof Collection<?> roles)) return List.of();
        return roles.stream().map(String::valueOf).filter(role -> role.equals(CLIENT) || role.equals(ADVISOR) || role.equals(BOT))
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
    }
}
