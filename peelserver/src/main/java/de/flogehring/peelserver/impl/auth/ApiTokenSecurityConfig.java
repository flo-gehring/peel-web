package de.flogehring.peelserver.impl.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Optional;

import static de.flogehring.peelserver.api.data.auth.ApiTokenData.Scope.*;
import static org.springframework.http.HttpMethod.*;

@Slf4j
@Configuration
class ApiTokenSecurityConfig {
    @Bean
    @Order(1)
    SecurityFilterChain apiTokenChain(HttpSecurity http, ApiTokenService tokens, ObjectMapper mapper) throws Exception {
        var path = PathPatternRequestMatcher.withDefaults();
        return http
                .securityMatcher(request -> request.getHeader(HttpHeaders.AUTHORIZATION) != null
                        && path.matcher("/api/**").matches(request))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                                    FilterChain chain) throws ServletException, IOException {
                        var headers = request.getHeaders(HttpHeaders.AUTHORIZATION);
                        var authorization = headers.nextElement();
                        Optional<ApiTokenPrincipal> verified;
                        try {
                            verified = !headers.hasMoreElements() && authorization.regionMatches(true, 0, "Bearer ", 0, 7)
                                    ? tokens.authenticate(authorization.substring(7)) : Optional.empty();
                        } catch (DataAccessException exception) {
                            SecurityConfig.writeError(mapper, response, 503, "auth_unavailable", "Authentication is temporarily unavailable.");
                            return;
                        }
                        if (verified.isEmpty()) {
                            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            SecurityConfig.writeError(mapper, response, 401, "invalid_api_token", "Invalid or expired API token.");
                            return;
                        }
                        var principal = verified.get();
                        var context = SecurityContextHolder.createEmptyContext();
                        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                                principal, null, principal.getAuthorities()));
                        SecurityContextHolder.setContext(context);
                        chain.doFilter(request, response);
                        if (!request.getMethod().equals("GET") && response.getStatus() < 300) {
                            log.info("API token action user={} project={} token={} method={} status={}",
                                    principal.getUserId().id(), principal.projectId().id(), principal.tokenId(),
                                    request.getMethod(), response.getStatus());
                        }
                    }
                }, AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        // The file services enforce the resource type after resolving the stored discriminator.
                        .requestMatchers(path.matcher(GET, "/api/projects/list"), path.matcher(GET, "/api/projects/{projectId}"),
                                path.matcher(GET, "/api/projects/{projectId}/files"),
                                path.matcher(GET, "/api/projects/{projectId}/files/{fileId}"),
                                path.matcher(POST, "/api/projects/{projectId}/files"),
                                path.matcher(PUT, "/api/projects/{projectId}/files/{fileId}")).authenticated()
                        .requestMatchers(path.matcher(GET, "/api/projects/{projectId}/files/{fileId}/blocks"),
                                path.matcher(POST, "/api/scripts/analyze")).hasAuthority(SCRIPTS_READ.name())
                        .requestMatchers(path.matcher(PUT, "/api/scripts/run")).hasAuthority(SCRIPTS_RUN.name())
                        .requestMatchers(path.matcher(POST, "/api/documents/preview"),
                                path.matcher(POST, "/api/documents/preview-stored/{id}")).hasAuthority(DOCUMENTS_PREVIEW.name())
                        .requestMatchers(path.matcher(GET, "/api/render-config/default")).hasAuthority(RENDER_CONFIGS_READ.name())
                        .requestMatchers(path.matcher(GET, "/api/projects/{projectId}/print-jobs"),
                                path.matcher(GET, "/api/projects/{projectId}/print-jobs/{id}"),
                                path.matcher(GET, "/api/print-jobs/{id}/data"),
                                path.matcher(GET, "/api/print-jobs/{id}/file/{fileId}")).hasAuthority(PRINT_JOBS_READ.name())
                        .requestMatchers(path.matcher(POST, "/api/projects/{projectId}/print-jobs"),
                                path.matcher(PUT, "/api/print-jobs/{id}/data"),
                                path.matcher(POST, "/api/print-jobs/{id}/run")).hasAuthority(PRINT_JOBS_RUN.name())
                        .anyRequest().denyAll())
                .exceptionHandling(exceptions -> exceptions.accessDeniedHandler((request, response, exception) ->
                        SecurityConfig.writeError(mapper, response, 403, "forbidden", "The token does not allow this action.")))
                .build();
    }
}
