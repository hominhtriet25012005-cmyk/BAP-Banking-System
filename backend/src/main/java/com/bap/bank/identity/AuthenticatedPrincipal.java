package com.bap.bank.identity;

import com.bap.bank.identity.internal.domain.UserRole;
import java.util.List;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.Authentication;

/** Xác định người gọi từ các trường trong token mà máy chủ tài nguyên đã xác minh. */
public record AuthenticatedPrincipal(Long userId, String email, String role) {

    public static AuthenticatedPrincipal from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken token) || !token.isAuthenticated()) {
            throw new IllegalArgumentException("An authenticated JWT is required.");
        }
        List<String> roles = token.getToken().getClaimAsStringList("roles");
        if (roles == null || roles.size() != 1) {
            throw new IllegalArgumentException("A single role claim is required.");
        }
        return new AuthenticatedPrincipal(Long.valueOf(token.getToken().getSubject()),
                token.getToken().getClaimAsString("email"), UserRole.fromClaim(roles.getFirst()).name());
    }
}
