package elmifdali.creditservice.controllers;

import elmifdali.creditservice.dtos.Requester;
import elmifdali.creditservice.security.KeycloakRoles;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.Map;

public final class Callers {
    private Callers() {
    }

    public static Requester of(Jwt jwt) {
        String name = jwt.getClaimAsString("name");
        if (name == null || name.isBlank()) name = jwt.getClaimAsString("preferred_username");
        return new Requester(jwt.getSubject(), name, jwt.getClaimAsString("email"), isAdvisor(jwt));
    }

    private static boolean isAdvisor(Jwt jwt) {
        return jwt.getClaim("realm_access") instanceof Map<?, ?> access
                && access.get("roles") instanceof Collection<?> roles
                && roles.contains(KeycloakRoles.ADVISOR);
    }
}
