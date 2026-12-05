package tz.co.chambaka.glyt.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tz.co.chambaka.glyt.logging.CorrelationIdFilter;
import tz.co.chambaka.glyt.logging.CorrelationIds;
import tz.co.chambaka.glyt.logging.RequestLoggingFilter;
import tz.co.chambaka.glyt.security.JwtAuthenticationFilter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CorrelationIdFilter correlationIdFilter;
    private final RequestLoggingFilter requestLoggingFilter;
    private final AppProperties appProperties;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            CorrelationIdFilter correlationIdFilter,
            RequestLoggingFilter requestLoggingFilter,
            AppProperties appProperties
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.correlationIdFilter = correlationIdFilter;
        this.requestLoggingFilter = requestLoggingFilter;
        this.appProperties = appProperties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/auth/reset-password",
                                "/api/v1/customer/auth/register",
                                "/api/v1/customer/auth/login",
                                "/api/v1/customer/auth/refresh",
                                "/api/v1/customer/auth/forgot-password",
                                "/api/v1/customer/auth/reset-password",
                                "/api/v1/partner-portal/register",
                                "/api/v1/partner-portal/login",
                                "/api/v1/partner-portal/forgot-password",
                                "/api/v1/partner-portal/reset-password",
                                "/api/v1/public/**",
                                "/api/v1/pricing",
                                "/api/v1/quotations",
                                "/api/v1/quotations/**",
                                "/api/v1/payments/webhooks/**",
                                "/api/v1/payments/sandbox/**",
                                "/track/**",
                                "/brand/**",
                                "/admin/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/actuator/health"
                        ).permitAll()
                        .requestMatchers("/api/v1/deliveries/**").hasAnyRole("DRIVER", "ZNZ_OFFICER", "ADMIN")
                        .requestMatchers("/api/v1/auth/**", "/api/v1/bags/{id}/transit-hotel", "/api/v1/bags/{id}/deliver-hotel").authenticated()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/bags/{id}").authenticated()
                        .anyRequest().access(new org.springframework.security.web.access.expression.WebExpressionAuthorizationManager(
                                "isAuthenticated() and !hasRole('DRIVER')"))
                )
                .addFilterBefore(correlationIdFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(requestLoggingFilter, CorrelationIdFilter.class)
                .addFilterAfter(jwtAuthenticationFilter, RequestLoggingFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        LinkedHashSet<String> patterns = new LinkedHashSet<>();
        patterns.add("http://localhost:*");
        patterns.add("http://127.0.0.1:*");
        if (appProperties.cors() != null && appProperties.cors().allowedOrigins() != null) {
            for (String origin : appProperties.cors().allowedOrigins()) {
                if (origin != null && !origin.isBlank()) {
                    patterns.add(origin.trim());
                }
            }
        }
        configuration.setAllowedOriginPatterns(new ArrayList<>(patterns));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                CorrelationIds.HEADER,
                CorrelationIds.REQUEST_ID_HEADER
        ));
        configuration.setExposedHeaders(List.of(CorrelationIds.HEADER));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
