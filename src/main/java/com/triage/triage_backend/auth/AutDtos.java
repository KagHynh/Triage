package com.triage.triage_backend.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AutDtos {
	private AutDtos () {}
	
	/* Ko ep do dai mat khau  */
	
	public record LoginRequest(@NotBlank(message = "Email là bắt buộc") @Size(max = 255,message = "Email tối đa 255 ký tự") String email,
							   @NotBlank(message = "Mật khẩu là bắt buộc")@Size(max = 72,message = "Mật khẩu tối đa 72 ký tự") String password){}
	
	
	/* tra thong tin ve (khong bao gom mat khau )*/
	public record UserInfo( long id, String email, String role, String fullname , Long patientId, Long employeeId, Long departmentId ) {}
	public record LoginResponse(String accessToken, String tokenType , long expiresInSeconds, UserInfo user){}
	
	/* ma hoa BCrypt dung 72 bit dau lam mk  */
	public record ChangePasswordRequest( @NotBlank (message =" Nhập mật khẩu hiện tại") String currentPassword, @NotBlank(message = " Nhập mật khẩu mới") @Size(max = 72, min = 8,message = "Mật khẩu mới phải từ 8 đến 72 ký tự")String newPassword) {}
	
	
	
	
}
