package com.triage.triage_backend.auth;



import com.triage.triage_backend.auth.AutDtos.*;
import com.triage.triage_backend.auth.UserRepository.Profile;
import com.triage.triage_backend.auth.UserRepository.UserAccount;
import com.triage.triage_backend.common.exception.ApiException;
import com.triage.triage_backend.security.JwtService;
import com.triage.triage_backend.auth.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;


@SuppressWarnings("unused")
@Service
public class AuthService
{
	private static final String  BAD_CREDENTIALS = "Email hoặc mật khẩu không đúng";
	
	private final UserRepository users;
	private final PasswordEncoder encoder ;
	 private final JwtService jwt;
	 
/* tao dummy de chong do email */	
	 private final String dummyHash;
	 public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt)
	 {
		 this.users=users;
		 this.encoder=encoder;
		 this.jwt=jwt;
		 this.dummyHash = encoder.encode(BAD_CREDENTIALS);
		 
	 }
	 public LoginResponse login(LoginRequest req)
	 {
		 UserAccount user = users.findByEmail(req.email().trim()).orElse(null);
		 boolean matched = encoder.matches(req.password(), user != null ? user.passHash() : dummyHash);
		 if(user== null || !matched)
		 {
			 throw new ApiException(HttpStatus.UNAUTHORIZED , BAD_CREDENTIALS);
		 }
		 if(!user.active())
		 {
			 throw new ApiException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
		 }
		 Profile profile = users.findProfile(user.id());
	        JwtService.IssuedToken token = jwt.issue(
	                user.id(), user.email(), user.role(), profile.patientId(),profile.employeeId());
	        users.touchLastLogin(user.id());
	        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(), toInfo(user, profile));

		 
	
	 }
	 public UserInfo me(long userId) {
	        UserAccount user = activeUser(userId);
	        return toInfo(user, users.findProfile(userId));
	    }

	    public void changePassword(long userId, ChangePasswordRequest req) {
	        UserAccount user = activeUser(userId);
	        if (!encoder.matches(req.currentPassword(), user.passHash())) {
	            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng");
	        }
	        if (req.currentPassword().equals(req.newPassword())) {
	            throw new ApiException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại");
	        }
	        users.updatePassword(userId, encoder.encode(req.newPassword()));
	    }

	    /** Token còn hạn nhưng tài khoản đã bị xóa/khóa thì coi như hết phiên. */
	    private UserAccount activeUser(long userId) {
	        UserAccount user = users.findById(userId).orElseThrow(
	                () -> new ApiException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại"));
	        if (!user.active()) {
	            throw new ApiException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
	        }
	        return user;
	    }

	    private static UserInfo toInfo(UserAccount user, Profile profile) {
	        return new UserInfo(user.id(), user.email(), user.role(), profile.fullName(),
	                profile.patientId(), profile.employeeId(), profile.departmentId());
	    }

	
}
