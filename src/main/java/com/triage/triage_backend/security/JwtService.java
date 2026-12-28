package com.triage.triage_backend.security;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
	
	public static final String ISSURE= "triage-backend";
	
	public record IssuedToken(String value, long expiresInSeconds) {}
	
	 private final JwtEncoder encoder;
	 private final long expirationMinutes;
	 
	 public JwtService (JwtEncoder encoder, @Value("${app.sercurity.jwt-expiration-minutes:480}") long expirationMinutes)
	 {
		 this.encoder=encoder;
		 this.expirationMinutes=expirationMinutes;
	 }
	 
	 public IssuedToken issue(long userId, String email, String role, Long patientId, Long employeeId) 
	{
		 Instant now = Instant.now();
		 JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
				 		.issuer(ISSURE)
				 		.issuedAt(now)
				 		.expiresAt(now.plus(expirationMinutes,ChronoUnit.MINUTES))
				 		.subject(String.valueOf(userId))
				 		.claim("email",email)
				 		.claim("role", role);
		 if(patientId!=null)
		 {
			 claims.claim("pid",patientId);
		 }
		 if(employeeId!=null)
		 {
			 claims.claim("eid", employeeId);
		 }
		 
		 JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		 String token = encoder.encode(JwtEncoderParameters.from(header,claims.build())).getTokenValue();
		 return new IssuedToken(token, expirationMinutes *60);
				 
		 
	}

	
	 	
	
	
}
