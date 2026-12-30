package com.example.demo;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatAppApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void usersCanSignUpSignInAndExchangePrivateMessages() throws Exception {
		mockMvc.perform(post("/signup").with(csrf())
				.param("displayName", "Jamie Rivera")
				.param("phoneNumber", "+14155550123")
				.param("password", "password-one"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/signin?registered"));

		mockMvc.perform(post("/signup").with(csrf())
				.param("displayName", "Alex Morgan")
				.param("phoneNumber", "+14155550124")
				.param("password", "password-two"))
			.andExpect(status().is3xxRedirection());

		mockMvc.perform(post("/signup").with(csrf())
				.param("displayName", "Another Jamie")
				.param("phoneNumber", "+14155550123")
				.param("password", "password-three"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("An account with this phone number already exists.")));

		MvcResult login = mockMvc.perform(post("/signin").with(csrf())
				.param("phoneNumber", "+14155550123")
				.param("password", "password-one"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/chat"))
			.andReturn();
		MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

		mockMvc.perform(post("/chat/send").with(csrf()).session(session)
				.param("recipientPhoneNumber", "+14155550124")
				.param("content", "Coffee this weekend?"))
			.andExpect(status().is3xxRedirection());

		mockMvc.perform(get("/chat").param("with", "+14155550124").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Coffee this weekend?")));

		mockMvc.perform(post("/chat/api/messages").with(csrf()).session(session)
				.param("recipientPhoneNumber", "+14155550124")
				.param("content", "This appears without reloading."))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("\"content\":\"This appears without reloading.\"")));

		mockMvc.perform(get("/chat/api/messages").param("with", "+14155550124").param("after", "0").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("\"content\":\"This appears without reloading.\"")));

		mockMvc.perform(get("/chat/api/contacts").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("\"+14155550124\"")));

		mockMvc.perform(get("/chat/api/contacts").header("X-Chat-User", "+14155550124").session(session))
			.andExpect(status().isConflict());
	}

	@Test
	void passwordResetDoesNotConfirmWhetherPhoneNumberExists() throws Exception {
		mockMvc.perform(post("/forgot-password").with(csrf())
				.param("phoneNumber", "+14155550199"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/reset-password"));

		mockMvc.perform(post("/reset-password").with(csrf())
				.param("phoneNumber", "+14155550199")
				.param("code", "123456")
				.param("newPassword", "new-password")
				.param("confirmPassword", "new-password"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("That code is invalid or expired.")));
	}
}
