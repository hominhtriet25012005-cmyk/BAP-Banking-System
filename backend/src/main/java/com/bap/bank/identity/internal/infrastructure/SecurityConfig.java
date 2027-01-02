package com.bap.bank.identity.internal.infrastructure;

import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.error.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Thiết lập quy tắc truy cập API và cách trả lỗi xác thực, phân quyền. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper, AuditFacade audit,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        // Lỗi bảo mật xảy ra trước khi yêu cầu đến MVC. Dùng cùng các trường ProblemDetail cấp cao nhất như bộ xử lý lỗi MVC.
        ObjectMapper problems = objectMapper.copy().addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            writeProblem(problems, request, response, HttpStatus.UNAUTHORIZED);
        };
        AccessDeniedHandler forbidden = (request, response, exception) -> {
            AuthenticatedPrincipal actor = auditActor();
            audit.recordSecurityEvent(new AuditEventCommand(actor == null ? null : actor.userId(),
                    actor == null ? null : actor.role(), "ACCESS_DENIED_403", null, null,
                    AuditOutcome.DENIED, request.getRemoteAddr(), null));
            writeProblem(problems, request, response, HttpStatus.FORBIDDEN);
        };

        // Ứng dụng khách gửi token Bearer trong mỗi yêu cầu, nên API không cần phiên đăng nhập hay cơ chế chống CSRF dành cho xác thực bằng cookie.
        return http
                .cors(cors -> cors.configurationSource(portalCors()))
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/v1/system/**", "/api/v1/auth/register", "/api/v1/auth/login",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/actuator/health")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/customers/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/accounts/**").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/transactions", "/api/v1/transactions/**")
                        .hasAnyRole("CUSTOMER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/transactions/transfers").hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/auth/me").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }

    private static AuthenticatedPrincipal auditActor() {
        try {
            return AuthenticatedPrincipal.from(SecurityContextHolder.getContext().getAuthentication());
        } catch (IllegalArgumentException exception) {
            // Vẫn ghi nhật ký từ chối khi token đã xác minh không có danh tính người gọi hợp lệ.
            return null;
        }
    }

    private static CorsConfigurationSource portalCors() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of("http://localhost:5173"));
        cors.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, "Idempotency-Key"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    private static void writeProblem(ObjectMapper mapper, HttpServletRequest request,
            HttpServletResponse response, HttpStatus status) throws IOException {
        ProblemDetail problem = GlobalExceptionHandler.problem(status, URI.create(request.getRequestURI()));
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problem);
    }
}
