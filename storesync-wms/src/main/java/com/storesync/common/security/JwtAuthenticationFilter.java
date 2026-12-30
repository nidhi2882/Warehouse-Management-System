package com.storesync.common.security;

import com.storesync.user.UserAccessService;
import com.storesync.user.UserAuthSnapshot;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserAccessService userAccessService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(BEARER_PREFIX.length()).trim();
        Optional<JwtService.JwtClaims> claimsOpt = jwtService.parseAndValidate(token);
        if (claimsOpt.isPresent() && SecurityContextHolder.getContext().getAuthentication() == null) {
            JwtService.JwtClaims claims = claimsOpt.get();
            Optional<UserAuthSnapshot> snapshotOpt = userAccessService.findAuthSnapshotById(claims.userId());
            if (snapshotOpt.isPresent()) {
                UserAuthSnapshot snapshot = snapshotOpt.get();
                // Always verify active flag and token_version from DB, and authorise using fresh DB role/warehouses.
                if (snapshot.active() && snapshot.tokenVersion() == claims.tokenVersion()) {
                    UserPrincipal principal = new UserPrincipal(snapshot);
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            principal.getAuthorities()
                    );
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }
        }

        filterChain.doFilter(request, response);
    }
}
