package com.storesync.auth;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.exception.TooManyRequestsException;
import com.storesync.common.security.JwtService;
import com.storesync.common.security.UserPrincipal;
import com.storesync.user.UserAccessService;
import com.storesync.user.UserAuthSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    // Used when email is unknown so BCrypt work runs on every login attempt (uniform timing).
    private static final String DUMMY_BCRYPT_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoO5f7sI7G0V1l5z3kJ4M5V6w8fG5p4W8e";

    private final UserAccessService userAccessService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final LoginRateLimiter loginRateLimiter;

    @Override
    @Transactional
    public LoginResponse login(LoginRequest request, String clientIp) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (loginRateLimiter.isBlocked(normalizedEmail, clientIp)) {
            auditService.logIndependentFailure(null, "LOGIN_RATE_LIMITED", "USER", null,
                    "Rate-limited login for email=" + normalizedEmail + ", ip=" + clientIp);
            throw new TooManyRequestsException("Too many failed login attempts. Please try again later.");
        }

        Optional<UserAuthSnapshot> userOpt = userAccessService.findAuthSnapshotByEmail(normalizedEmail);
        String hashToVerify = userOpt.map(UserAuthSnapshot::passwordHash).orElse(DUMMY_BCRYPT_HASH);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToVerify);

        if (userOpt.isEmpty() || !passwordMatches || !userOpt.get().active()) {
            Long userId = userOpt.map(UserAuthSnapshot::id).orElse(null);
            loginRateLimiter.recordFailure(normalizedEmail, clientIp);
            auditService.logIndependentFailure(userId, "LOGIN_FAILED", "USER", userId,
                    "Failed login for email=" + normalizedEmail + ", ip=" + clientIp);
            throw new BadCredentialsException("Invalid email or password");
        }

        UserAuthSnapshot snapshot = userOpt.get();
        loginRateLimiter.clearEmail(normalizedEmail);
        UserPrincipal principal = new UserPrincipal(snapshot);
        String token = jwtService.generateToken(principal);

        auditService.log(snapshot.id(), "LOGIN", "USER", snapshot.id(), "User logged in");
        log.info("User logged in: userId={}, role={}", snapshot.id(), snapshot.role());

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                UserSummaryResponse.from(snapshot)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummaryResponse getCurrentUser(Long userId) {
        UserAuthSnapshot snapshot = userAccessService.findAuthSnapshotById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        return UserSummaryResponse.from(snapshot);
    }
}
