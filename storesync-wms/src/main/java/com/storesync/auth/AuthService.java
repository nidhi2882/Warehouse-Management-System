package com.storesync.auth;

public interface AuthService {

    LoginResponse login(LoginRequest request, String clientIp);

    UserSummaryResponse getCurrentUser(Long userId);
}
