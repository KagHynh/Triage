package com.triage.triage_backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.triage.triage_backend.common.exception.ErrorResponse;

//import com.triage.triage_backend.common.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Xử lý hai tình huống do tầng bảo mật chặn TRƯỚC khi vào controller:
 * - 401: chưa đăng nhập, token sai chữ ký hoặc đã hết hạn
 * - 403: đã đăng nhập nhưng vai trò không đủ quyền với đường dẫn đó
 * Trả về cùng định dạng JSON lỗi như các API khác.
 */
@Component
public class RestSecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper mapper;

    public RestSecurityErrorHandler(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException ex) throws IOException {
        write(response, 401, "Chưa đăng nhập, hoặc token không hợp lệ/đã hết hạn");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        write(response, 403, "Bạn không có quyền thực hiện thao tác này");
    }

    private void write(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getOutputStream(), ErrorResponse.of(status, message));
    }
}
