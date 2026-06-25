package com.session19_bai5.service;

import com.session19_bai5.dto.LoginRequest;
import com.session19_bai5.dto.RefreshTokenRequest;
import com.session19_bai5.dto.TokenResponse;
import com.session19_bai5.entity.RevokedToken;
import com.session19_bai5.entity.User;
import com.session19_bai5.repository.RevokedTokenRepository;
import com.session19_bai5.repository.UserRepository;
import com.session19_bai5.security.JwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final RevokedTokenRepository revokedTokenRepository;
    private final UserRepository userRepository;

    public AuthService(AuthenticationManager authenticationManager, JwtUtil jwtUtil,
                       RevokedTokenRepository revokedTokenRepository, UserRepository userRepository) {
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.revokedTokenRepository = revokedTokenRepository;
        this.userRepository = userRepository;
    }

    public ResponseEntity<?> login(LoginRequest loginRequest) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(), loginRequest.getPassword()));

            User user = userRepository.findByUsername(loginRequest.getUsername()).orElse(null);
            if (user == null) {
                return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không đúng.");
            }

            String accessToken = jwtUtil.generateAccessToken(
                    user.getUsername(), new ArrayList<>(user.getRoles()));
            String refreshToken = jwtUtil.generateRefreshToken(user.getUsername());

            TokenResponse tokenResponse = new TokenResponse(accessToken, refreshToken);
            return ResponseEntity.ok(tokenResponse);

        } catch (BadCredentialsException e) {
            return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không đúng.");
        }
    }

    public ResponseEntity<?> refreshToken(RefreshTokenRequest request) {
        String refreshToken = request.getRefreshToken();

        try {
            Claims claims = jwtUtil.getClaims(refreshToken);

            String tokenType = claims.get("type", String.class);
            if (!"REFRESH".equals(tokenType)) {
                return buildErrorResponse(HttpStatus.BAD_REQUEST, "Token không phải là Refresh Token.");
            }

            if (revokedTokenRepository.existsByToken(refreshToken)) {
                return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Refresh Token đã bị thu hồi. Vui lòng đăng nhập lại.");
            }

            String username = claims.getSubject();
            User user = userRepository.findByUsername(username).orElse(null);
            if (user == null || !user.isEnabled()) {
                return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại hoặc đã bị vô hiệu hóa.");
            }

            String newAccessToken = jwtUtil.generateAccessToken(username, new ArrayList<>(user.getRoles()));

            Map<String, String> response = new HashMap<>();
            response.put("accessToken", newAccessToken);
            response.put("tokenType", "Bearer");
            return ResponseEntity.ok(response);

        } catch (ExpiredJwtException e) {
            return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Refresh Token đã hết hạn. Vui lòng đăng nhập lại.");
        } catch (SignatureException e) {
            return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Token không hợp lệ. Chữ ký không đúng.");
        } catch (MalformedJwtException e) {
            return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Token không đúng định dạng.");
        } catch (Exception e) {
            return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Token không hợp lệ.");
        }
    }

    public ResponseEntity<?> revokeToken(RefreshTokenRequest request) {
        String refreshToken = request.getRefreshToken();

        try {
            Claims claims = jwtUtil.getClaims(refreshToken);
            String username = claims.getSubject();

            if (revokedTokenRepository.existsByToken(refreshToken)) {
                Map<String, String> response = new HashMap<>();
                response.put("message", "Token đã được thu hồi trước đó.");
                return ResponseEntity.ok(response);
            }

            RevokedToken revokedToken = new RevokedToken(refreshToken, LocalDateTime.now(), username);
            revokedTokenRepository.save(revokedToken);

            Map<String, String> response = new HashMap<>();
            response.put("message", "Thu hồi Token thành công. Phiên làm việc đã bị chấm dứt.");
            return ResponseEntity.ok(response);

        } catch (ExpiredJwtException e) {
            return buildErrorResponse(HttpStatus.BAD_REQUEST, "Token đã hết hạn, không cần thu hồi.");
        } catch (SignatureException | MalformedJwtException e) {
            return buildErrorResponse(HttpStatus.BAD_REQUEST, "Token không hợp lệ, không thể thu hồi.");
        } catch (Exception e) {
            return buildErrorResponse(HttpStatus.BAD_REQUEST, "Token không hợp lệ.");
        }
    }

    private ResponseEntity<?> buildErrorResponse(HttpStatus status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
