package com.tl.spring_boot1.security;

import com.tl.spring_boot1.model.User;
import com.tl.spring_boot1.repository.UserRepository;
import com.tl.spring_boot1.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;
import java.util.Collections;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final AuthenticationEntryPoint authenticationEntryPoint;

    public JwtAuthenticationFilter(JwtUtil jwtUtil, UserRepository userRepository, AuthenticationEntryPoint authenticationEntryPoint) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.authenticationEntryPoint = authenticationEntryPoint;
    }

    @Override
    protected void doFilterInternal( HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {

        // 1. Extract Authorization header
        final String authHeader = request.getHeader("Authorization");

        // 2. Check if header exists and starts with "Bearer "
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response); // do not throw otherwise public endpoints will be blocked as well
            return;
        }

        User user;

        try{
            // 3. Extract token (remove "Bearer " prefix)
            final String token = authHeader.substring(7);

            // 4. Validate token
            if (!jwtUtil.validateToken(token)) {
                throw new BadCredentialsException("Invalid access token");
            }

            // 5. Extract user ID from token
            Integer userId = jwtUtil.getIdFromToken(token);

            // 6. Load user from database
            user = userRepository.findById(userId).orElse(null);
            if (user == null) {
                throw new BadCredentialsException("User not found");
            }
        }catch(BadCredentialsException ex){
            authenticationEntryPoint.commence(request, response, ex);
            return;
            /*
                return immediately so that request can not be processed further in filter chain.
                Since this filter is registered before 'ExceptionTranslationFilter' this exception thrown here
                can't be caught by this. That's why manually invoking 'authenticationEntryPoint' handler.
                NOTE:
                filterChain.doFilter() should not be put inside above try block otherwise if later downstream
                filters throws exception then it might be caught by our this catch block
             */
        }

        // 7. Create Spring Security authentication object
        SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + user.getRole().toUpperCase());
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user,
                null,
                Collections.singletonList(authority)
        );
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        // 8. Set authentication in Spring Security context
        SecurityContextHolder.getContext().setAuthentication(authentication);

        // 9. Continue filter chain
        filterChain.doFilter(request, response);
    }
}