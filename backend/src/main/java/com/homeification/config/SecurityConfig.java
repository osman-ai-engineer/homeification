package com.homeification.config;

import com.homeification.service.security.SessionService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

/**
 * Who may ask the backend for what.
 * The website can hide a button, but that is never the only protection: every request is checked here.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * What a page of ours may load: only our own files. No script, style, font or frame from anywhere
     * else, nobody may show our pages inside theirs, and a form posts only to us. Pictures may also be
     * `data:` and `blob:`, for a drawn signature and for a photo that is shown before it is sent.
     */
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; img-src 'self' data: blob:; "
            + "object-src 'none'; base-uri 'self'; form-action 'self'; "
            + "frame-ancestors 'none'";

    /** The website never asks for the camera, the microphone, the place or a payment. */
    static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=(), payment=()";

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Sign-in is ours, in SessionService. This stops Spring from inventing a user and a password of its own. */
    @Bean
    UserDetailsService noBuiltInUsers() {
        return username -> {
            throw new UsernameNotFoundException("Homeification has no built-in users.");
        };
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http, @Lazy SessionService sessions) throws Exception {
        http
                // No server-side login state: each request proves itself with its session cookie.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        // Every request proves itself with its cookie, so each one would count as a new
                        // sign-in and get a new token. Two requests at once then refuse each other: the
                        // page sends the old token while the browser already holds the new one. The token
                        // stays the same instead. The session cookie is SameSite=Strict, so another
                        // website can't send it anyway.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .headers(headers -> headers
                        .contentSecurityPolicy(policy -> policy.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .frameOptions(frame -> frame.deny())
                        // Sent only when the visitor came over an encrypted connection.
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", PERMISSIONS_POLICY)))
                .addFilterBefore(new SessionCookieFilter(sessions), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/session", "/api/session/demo", "/api/demo-accounts", "/api/demo-journey").permitAll()
                        // The public pages: the chatbot, the help articles and the contact form.
                        // They take details in, and give no customer's details out.
                        .requestMatchers("/api/chatbot", "/api/chatbot/**", "/api/help/**", "/api/contact", "/api/contact/**")
                        .permitAll()
                        // "Check your home yourself": anyone can read the guide.
                        .requestMatchers(HttpMethod.GET, "/api/home-check-guide").permitAll()
                        // The private link from an email: whoever holds it chooses a password. Nothing else is told.
                        .requestMatchers("/api/account-links/**").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        // Everything else is the website's own files and the health check.
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, ex) ->
                                answer(response, HttpServletResponse.SC_UNAUTHORIZED, "Sign in first."))
                        .accessDeniedHandler((request, response, ex) ->
                                answer(response, HttpServletResponse.SC_FORBIDDEN, "Your role can't do this.")))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
        return http.build();
    }

    private static void answer(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
