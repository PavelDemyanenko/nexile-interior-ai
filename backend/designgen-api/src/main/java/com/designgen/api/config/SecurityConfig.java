package com.designgen.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.designgen.api.filter.RateLimitFilter;
import com.designgen.api.security.JwtKeyProvider;

import java.util.List;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;

import com.designgen.api.security.SessionRevocationService;
import com.designgen.api.security.SessionRevocationValidator;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** Every role a registered (non-guest) account can hold. */
    private static final String[] REGISTERED_ROLES = {"USER", "PREMIUM", "ADMIN"};

    @Value("${security.enabled:true}")
    private boolean securityEnabled;

    @Value("${cors.allowed-origins:*}")
    private String[] allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @ConditionalOnProperty(name = "security.enabled", havingValue = "true", matchIfMissing = true)
    public JwtDecoder jwtDecoder(JwtKeyProvider keyProvider, SessionRevocationService revocationService) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keyProvider.getPublicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(), new SessionRevocationValidator(revocationService)));
        return decoder;
    }

    @Bean
    @ConditionalOnProperty(name = "security.enabled", havingValue = "true", matchIfMissing = true)
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of(allowedOrigins));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, RateLimitFilter rateLimitFilter) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(rateLimitFilter, AnonymousAuthenticationFilter.class);

        if (securityEnabled) {
            http.authorizeHttpRequests(authz -> authz
                            // Anonymous "guest" sessions are a storefront only (browse presets/products, prices,
                            // profile): anything that uploads, generates, orders or pays needs a registered
                            // account. Guests have no credits, no free generation and no user row, so these
                            // calls could only create junk tasks/uploads - refuse them at the door.
                            .requestMatchers(HttpMethod.POST,
                                    "/api/v1/uploads",
                                    "/api/v1/design/generate",
                                    "/api/v1/design/generate-manual",
                                    "/api/v1/design/generate-free-manual",
                                    "/api/v1/design/task/*/boost",
                                    "/api/v1/products/send-list",
                                    "/api/v1/billing/purchases")
                            .hasAnyRole(REGISTERED_ROLES)
                            .requestMatchers("/api/v1/orders/**").hasAnyRole(REGISTERED_ROLES)
                            .requestMatchers("/api/v1/auth/logout-all").authenticated()
                            .requestMatchers("/api/v1/auth/**").permitAll()
                            .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                            // env/beans/mappings/loggers/metrics expose internals (and let loggers be
                            // changed) - operators only, never any signed-in user or guest.
                            .requestMatchers("/actuator/**").hasRole("ADMIN")
                            .requestMatchers("/ws/**").permitAll()
            .requestMatchers("/api/v1/internal/**").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/presets/**").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/products/**").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/files/**").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/design/pricing").permitAll()
                            .anyRequest().authenticated())
                    .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                            jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        } else {
            http.authorizeHttpRequests(authz -> authz.anyRequest().permitAll());
        }

        return http.build();
    }
}
