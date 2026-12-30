package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LiveChatWebSocketTests {

	private static final Pattern CSRF_INPUT = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");

	@LocalServerPort
	private int port;

	@Test
	void twoUsersExchangeLiveMessagesAndDiscoverNewContactsOverWebSocket() throws Exception {
		HttpClient clientOne = HttpClient.newBuilder()
				.cookieHandler(new CookieManager())
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();
		HttpClient clientTwo = HttpClient.newBuilder()
				.cookieHandler(new CookieManager())
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();

		signUp(clientOne, "User One", "+14155550131", "password-one");
		signIn(clientOne, "+14155550131", "password-one");

		BlockingQueue<String> eventsOne = new LinkedBlockingQueue<>();
		WebSocket wsOne = connectWebSocket(clientOne, eventsOne);
		try {
			signUp(clientTwo, "User Two", "+14155550132", "password-two");

			String contactJoinedEvent = pollMatching(eventsOne, "\"type\":\"contact_joined\"");
			assertThat(contactJoinedEvent)
					.contains("\"phoneNumber\":\"+14155550132\"")
					.contains("\"displayName\":\"User Two\"");

			signIn(clientTwo, "+14155550132", "password-two");
			BlockingQueue<String> eventsTwo = new LinkedBlockingQueue<>();
			WebSocket wsTwo = connectWebSocket(clientTwo, eventsTwo);
			try {
				String chatHtmlOne = get(clientOne, "/chat?with=" + encode("+14155550132")).body();
				String csrfOne = extractCsrf(chatHtmlOne);

				HttpResponse<String> sendOne = postForm(clientOne, "/chat/api/messages",
						Map.of("recipientPhoneNumber", "+14155550132", "content", "Live hello!", "_csrf", csrfOne),
						"+14155550131");
				assertThat(sendOne.statusCode()).isEqualTo(200);
				assertThat(sendOne.body()).contains("\"content\":\"Live hello!\"");

				String msgForTwo = pollMatching(eventsTwo, "\"content\":\"Live hello!\"");
				assertThat(msgForTwo)
						.contains("\"mine\":false")
						.contains("\"senderPhoneNumber\":\"+14155550131\"")
						.contains("\"recipientPhoneNumber\":\"+14155550132\"");

				String chatHtmlTwo = get(clientTwo, "/chat?with=" + encode("+14155550131")).body();
				String csrfTwo = extractCsrf(chatHtmlTwo);

				HttpResponse<String> sendTwo = postForm(clientTwo, "/chat/api/messages",
						Map.of("recipientPhoneNumber", "+14155550131", "content", "Got it live!", "_csrf", csrfTwo),
						"+14155550132");
				assertThat(sendTwo.statusCode()).isEqualTo(200);

				String msgForOne = pollMatching(eventsOne, "\"content\":\"Got it live!\"");
				assertThat(msgForOne)
						.contains("\"mine\":false")
						.contains("\"senderPhoneNumber\":\"+14155550132\"");

				// Mismatched X-Chat-User simulates stale tab after another tab switched user
				HttpResponse<String> mismatch = postForm(clientOne, "/chat/api/messages",
						Map.of("recipientPhoneNumber", "+14155550132", "content", "Stale tab", "_csrf", csrfOne),
						"+14155550132");
				assertThat(mismatch.statusCode()).isEqualTo(409);
			} finally {
				wsTwo.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
			}
		} finally {
			wsOne.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
		}
	}

	@Test
	void unauthenticatedApiAndWebSocketRequestsAreRejected() throws Exception {
		HttpClient anonClient = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();

		HttpResponse<String> contactsRes = get(anonClient, "/chat/api/contacts");
		assertThat(contactsRes.statusCode()).isEqualTo(401);

		HttpResponse<String> messagesRes = get(anonClient, "/chat/api/messages?with=%2B14155550131&after=0");
		assertThat(messagesRes.statusCode()).isEqualTo(401);

		assertThatThrownBy(() -> connectWebSocket(anonClient, new LinkedBlockingQueue<>()))
				.isInstanceOf(Exception.class);
	}

	private void signUp(HttpClient client, String displayName, String phoneNumber, String password) throws Exception {
		String page = get(client, "/signup").body();
		String csrf = extractCsrf(page);
		HttpResponse<String> response = postForm(client, "/signup", Map.of(
				"displayName", displayName,
				"phoneNumber", phoneNumber,
				"password", password,
				"_csrf", csrf), null);
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.uri().toString()).contains("/signin?registered");
	}

	private void signIn(HttpClient client, String phoneNumber, String password) throws Exception {
		String page = get(client, "/signin").body();
		String csrf = extractCsrf(page);
		HttpResponse<String> response = postForm(client, "/signin", Map.of(
				"phoneNumber", phoneNumber,
				"password", password,
				"_csrf", csrf), null);
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.uri().toString()).contains("/chat");
	}

	private WebSocket connectWebSocket(HttpClient client, BlockingQueue<String> messages) throws Exception {
		return client.newWebSocketBuilder()
				.header("Origin", "http://localhost:" + port)
				.buildAsync(URI.create("ws://localhost:" + port + "/ws/chat"), new WebSocket.Listener() {
					private final StringBuilder buffer = new StringBuilder();

					@Override
					public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
						buffer.append(data);
						if (last) {
							messages.add(buffer.toString());
							buffer.setLength(0);
						}
						webSocket.request(1);
						return CompletableFuture.completedFuture(null);
					}
				})
				.get(5, TimeUnit.SECONDS);
	}

	private String pollMatching(BlockingQueue<String> queue, String expectedSubstring) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (System.nanoTime() < deadline) {
			String item = queue.poll(200, TimeUnit.MILLISECONDS);
			if (item != null && item.contains(expectedSubstring)) {
				return item;
			}
		}
		throw new AssertionError("Timed out waiting for WebSocket event containing: " + expectedSubstring);
	}

	private HttpResponse<String> get(HttpClient client, String path) throws Exception {
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + path))
				.GET()
				.build();
		return client.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> postForm(HttpClient client, String path, Map<String, String> params, String chatUser)
			throws Exception {
		StringBuilder body = new StringBuilder();
		for (Map.Entry<String, String> entry : params.entrySet()) {
			if (!body.isEmpty()) {
				body.append('&');
			}
			body.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
		}
		HttpRequest.Builder builder = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + path))
				.header("Accept", "application/json")
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()));
		if (chatUser != null) {
			builder.header("X-Chat-User", chatUser);
		}
		return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static String extractCsrf(String html) {
		Matcher matcher = CSRF_INPUT.matcher(html);
		if (!matcher.find()) {
			throw new IllegalStateException("CSRF input not found in HTML");
		}
		return matcher.group(1);
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}
}
