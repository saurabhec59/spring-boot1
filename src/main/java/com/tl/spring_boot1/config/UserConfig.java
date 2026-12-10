package com.tl.spring_boot1.config;

import com.tl.spring_boot1.repository.UserRepository;
import com.tl.spring_boot1.security.JwtAuthenticationFilter;
import com.tl.spring_boot1.util.JwtUtil;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class UserConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity, JwtUtil jwtUtil, UserRepository userRepository, AuthenticationEntryPoint authenticationEntryPoint) throws Exception{

        // Disable sessions (JWT is stateless)
        httpSecurity.sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
        );

        // Disable CSRF (not needed for stateless JWT)
        httpSecurity.csrf(csrf -> csrf.disable());

        httpSecurity.exceptionHandling(ex -> ex
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler((req, res, e) -> res.setStatus(HttpServletResponse.SC_FORBIDDEN))
        );

        // Add JWT filter before Spring Security's default authentication
        httpSecurity.addFilterBefore(
                new JwtAuthenticationFilter(jwtUtil, userRepository, authenticationEntryPoint),
                UsernamePasswordAuthenticationFilter.class
        );

        // Configure which endpoints need authentication
        httpSecurity.authorizeHttpRequests(auth -> auth
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()  // Login - public
                .requestMatchers(HttpMethod.POST, "/auth/refresh").permitAll() // refresh access token - public
                .requestMatchers(HttpMethod.POST, "/auth/logout").permitAll() // logout - public
                .requestMatchers(HttpMethod.POST, "/users").permitAll()       // Create user - public
                .requestMatchers(HttpMethod.GET, "/users").hasRole("ADMIN")   // filter sets "ROLE_ADMIN"  but here we are checking only "ADMIN" because spring will append "ROLE_"
                .anyRequest().authenticated()                                  // Everything else needs JWT
        );

        return httpSecurity.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder(){
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint(){ return new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED); }
}
