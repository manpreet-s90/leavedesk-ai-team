package com.leavedesk.security.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class JwtRoleConverterTest {

    @Test
    void jwtRolesClaimMapsToSpringAuthorities() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject("employee-1")
                .claim("roles", List.of("EMPLOYEE", "MANAGER", "HR"))
                .build();

        AbstractAuthenticationToken authentication = new JwtRoleConverter().convert(jwt);

        assertEquals(Set.of("ROLE_EMPLOYEE", "ROLE_MANAGER", "ROLE_HR"),
                authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .collect(Collectors.toSet()));
        assertEquals("employee-1", authentication.getName());
        assertTrue(authentication.isAuthenticated());
    }

    @Test
    void unknownRolesAreNotMappedToAuthorities() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject("employee-1")
                .claim("roles", List.of("ADMIN", "EMPLOYEE", "SUPERUSER"))
                .build();

        AbstractAuthenticationToken authentication = new JwtRoleConverter().convert(jwt);

        assertEquals(Set.of("ROLE_EMPLOYEE"),
                authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .collect(Collectors.toSet()));
    }

    @Test
    void roleListAcceptsOnlyExactRoleNames() {
        assertEquals(Set.of("ROLE_EMPLOYEE", "ROLE_MANAGER"),
                authoritiesForRolesClaim(List.of("EMPLOYEE", "hr", " HR ", "HR,MANAGER", "MANAGER")));
    }

    @Test
    void singleRoleTextAcceptsOnlyExactRoleName() {
        assertEquals(Set.of("ROLE_HR"), authoritiesForRolesClaim("HR"));
        assertEquals(Set.of(), authoritiesForRolesClaim("hr"));
        assertEquals(Set.of(), authoritiesForRolesClaim(" HR "));
        assertEquals(Set.of(), authoritiesForRolesClaim("HR,MANAGER"));
    }

    private static Set<String> authoritiesForRolesClaim(Object rolesClaim) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject("employee-1")
                .claim("roles", rolesClaim)
                .build();

        return new JwtRoleConverter().convert(jwt).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
