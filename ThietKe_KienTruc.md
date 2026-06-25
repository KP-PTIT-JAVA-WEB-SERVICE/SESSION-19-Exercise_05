# THIẾT KẾ KIẾN TRÚC - HỆ THỐNG ỦY QUYỀN VÀ THU HỒI PHIÊN LÀM VIỆC

## 1. Tổng quan kiến trúc

Hệ thống sử dụng cơ chế **Token-based Authentication** với cặp **Access Token** và **Refresh Token** dựa trên JWT (JSON Web Token).

- **Access Token**: Tuổi thọ ngắn (15 phút), dùng để truy cập tài nguyên API.
- **Refresh Token**: Tuổi thọ dài (7 ngày), dùng để cấp lại Access Token mới mà không cần đăng nhập lại.
- **Revoke Token**: Cơ chế thu hồi Refresh Token bằng cách lưu vào bảng `revoked_tokens` trong database.

---

## 2. Chiến lược lưu trữ trạng thái Revoke

### Lưu ở đâu?

Trạng thái Revoke được lưu trong **bảng `revoked_tokens`** của cơ sở dữ liệu (MySQL/H2).

| Cột           | Kiểu dữ liệu | Mô tả                               |
|---------------|---------------|--------------------------------------|
| id            | BIGINT (PK)   | Khóa chính tự tăng                  |
| token         | VARCHAR(500)  | Giá trị Refresh Token bị thu hồi    |
| revoked_at    | DATETIME      | Thời điểm thu hồi                   |
| username      | VARCHAR(100)  | Tên người dùng sở hữu Token         |

### Làm sao kiểm tra nhanh nhất?

- Khi client gửi Refresh Token để đổi Access Token mới, hệ thống **truy vấn bảng `revoked_tokens`** để kiểm tra token đó có trong danh sách đen hay không.
- Đánh **index trên cột `token`** để tối ưu tốc độ truy vấn.
- Nếu token nằm trong danh sách → trả về lỗi `401 Unauthorized`.

---

## 3. Sơ đồ luồng dữ liệu (Sequence Diagrams)

### Kịch bản 1: Đăng nhập - Cấp cặp Token

```mermaid
sequenceDiagram
    participant Client
    participant AuthController
    participant AuthenticationManager
    participant JwtUtil
    participant Database

    Client->>AuthController: POST /api/auth/login {username, password}
    AuthController->>AuthenticationManager: authenticate(username, password)
    AuthenticationManager->>Database: Kiểm tra thông tin user
    Database-->>AuthenticationManager: User hợp lệ
    AuthenticationManager-->>AuthController: Authentication thành công
    AuthController->>JwtUtil: generateAccessToken(username, roles)
    JwtUtil-->>AuthController: Access Token (TTL: 15 phút)
    AuthController->>JwtUtil: generateRefreshToken(username)
    JwtUtil-->>AuthController: Refresh Token (TTL: 7 ngày)
    AuthController-->>Client: 200 OK {accessToken, refreshToken}
```

### Kịch bản 2: Dùng Refresh Token đổi Access Token mới

```mermaid
sequenceDiagram
    participant Client
    participant AuthController
    participant JwtUtil
    participant RevokedTokenRepository
    participant Database

    Client->>AuthController: POST /api/auth/refresh {refreshToken}
    AuthController->>JwtUtil: validateToken(refreshToken)
    alt Token không hợp lệ hoặc hết hạn
        JwtUtil-->>AuthController: Token invalid/expired
        AuthController-->>Client: 401 Unauthorized - Token không hợp lệ
    end
    JwtUtil-->>AuthController: Token hợp lệ, trích xuất username
    AuthController->>RevokedTokenRepository: existsByToken(refreshToken)
    RevokedTokenRepository->>Database: SELECT * FROM revoked_tokens WHERE token = ?
    Database-->>RevokedTokenRepository: Kết quả
    alt Token đã bị thu hồi (Revoked)
        RevokedTokenRepository-->>AuthController: true
        AuthController-->>Client: 401 Unauthorized - Token đã bị thu hồi
    end
    RevokedTokenRepository-->>AuthController: false (Token chưa bị thu hồi)
    AuthController->>JwtUtil: generateAccessToken(username, roles)
    JwtUtil-->>AuthController: Access Token mới (TTL: 15 phút)
    AuthController-->>Client: 200 OK {accessToken}
```

### Kịch bản 3: Thu hồi Token (Revoke)

```mermaid
sequenceDiagram
    participant Admin/User
    participant AuthController
    participant JwtUtil
    participant RevokedTokenRepository
    participant Database

    Admin/User->>AuthController: POST /api/auth/revoke {refreshToken}
    AuthController->>JwtUtil: validateToken(refreshToken)
    alt Token không hợp lệ
        JwtUtil-->>AuthController: Token invalid
        AuthController-->>Client: 400 Bad Request - Token không hợp lệ
    end
    JwtUtil-->>AuthController: Token hợp lệ, trích xuất username
    AuthController->>RevokedTokenRepository: existsByToken(refreshToken)
    alt Token đã bị thu hồi trước đó
        RevokedTokenRepository-->>AuthController: true
        AuthController-->>Admin/User: 200 OK - Token đã được thu hồi trước đó
    end
    RevokedTokenRepository-->>AuthController: false
    AuthController->>RevokedTokenRepository: save(RevokedToken)
    RevokedTokenRepository->>Database: INSERT INTO revoked_tokens
    Database-->>RevokedTokenRepository: Lưu thành công
    RevokedTokenRepository-->>AuthController: Đã lưu
    AuthController-->>Admin/User: 200 OK - Thu hồi Token thành công
```

---

## 4. Luồng xử lý Filter Chain trong Spring Security

```mermaid
flowchart TD
    A[Client gửi HTTP Request] --> B{Request có header Authorization?}
    B -- Không --> C[Cho phép truy cập các endpoint công khai: /api/auth/**]
    B -- Có --> D[JwtAuthenticationFilter trích xuất Token]
    D --> E{Token hợp lệ?}
    E -- Không: Hết hạn --> F[Trả về 401 - Access Token đã hết hạn]
    E -- Không: Sai chữ ký --> G[Trả về 401 - Token không hợp lệ]
    E -- Có --> H[Thiết lập SecurityContext với thông tin user]
    H --> I[Tiếp tục Filter Chain]
    I --> J{User có quyền truy cập endpoint?}
    J -- Có --> K[Trả về dữ liệu 200 OK]
    J -- Không --> L[Trả về 403 Forbidden]
```

---

## 5. Xử lý các bẫy dữ liệu (Edge Cases)

| Kịch bản | Input | Xử lý | HTTP Response |
|-----------|-------|--------|---------------|
| Access Token hết hạn | Token expired trong header | JwtAuthenticationFilter bắt `ExpiredJwtException` | `401` - "Access Token đã hết hạn. Vui lòng sử dụng Refresh Token để lấy token mới." |
| Refresh Token đã bị Revoke | Refresh Token trong blacklist | Kiểm tra bảng `revoked_tokens` | `401` - "Refresh Token đã bị thu hồi. Vui lòng đăng nhập lại." |
| Token sai định dạng/chữ ký | Token bị chỉnh sửa | JwtUtil bắt `SignatureException`, `MalformedJwtException` | `401` - "Token không hợp lệ." |

---

## 6. Cấu trúc thư mục dự án

```
src/main/java/com/session19_bai5/
├── Session19Bai5Application.java
├── config/
│   └── SecurityConfig.java
├── controller/
│   ├── AuthController.java
│   └── EmployeeController.java
├── dto/
│   ├── LoginRequest.java
│   ├── TokenResponse.java
│   └── RefreshTokenRequest.java
├── entity/
│   ├── User.java
│   └── RevokedToken.java
├── repository/
│   ├── UserRepository.java
│   └── RevokedTokenRepository.java
├── security/
│   ├── JwtUtil.java
│   ├── JwtAuthenticationFilter.java
│   ├── JwtAuthenticationEntryPoint.java
│   └── CustomUserDetailsService.java
└── service/
    └── AuthService.java
```
