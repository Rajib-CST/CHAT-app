package com.example.demo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		return http
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers("/", "/signup", "/signin", "/forgot-password", "/reset-password", "/css/**",
								"/error")
						.permitAll()
						.anyRequest().authenticated())
				.exceptionHandling(exception -> exception
						.defaultAuthenticationEntryPointFor(
								new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
								request -> {
									String path = request.getServletPath();
									return path.startsWith("/chat/api/") || path.startsWith("/ws/");
								}))
				.formLogin(form -> form
						.loginPage("/signin")
						.loginProcessingUrl("/signin")
						.usernameParameter("phoneNumber")
						.passwordParameter("password")
						.defaultSuccessUrl("/chat", true)
						.failureUrl("/signin?error"))
				.logout(logout -> logout.logoutSuccessUrl("/signin?logout"))
				.build();
	}

	@Bean
	UserDetailsService userDetailsService(AppUserRepository users) {
		return phoneNumber -> users.findByPhoneNumber(phoneNumber)
				.orElseThrow(() -> new UsernameNotFoundException("No account for this phone number"));
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
	}
}
