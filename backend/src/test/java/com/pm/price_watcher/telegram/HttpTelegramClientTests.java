package com.pm.price_watcher.telegram;

import com.pm.price_watcher.telegram.TelegramClient.Update;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Bot API wire format against a mock server (no network). */
class HttpTelegramClientTests {

	private static final String BASE = HttpTelegramClient.API + "123:SECRET";

	MockRestServiceServer server;
	HttpTelegramClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
		server = MockRestServiceServer.bindTo(builder).build();
		RestClient rest = builder.build();
		client = new HttpTelegramClient(rest, rest);
	}

	@Test
	void getUpdatesParsesMessagesAndOtherUpdates() {
		server.expect(requestTo(BASE + "/getUpdates")).andExpect(method(HttpMethod.POST))
				.andExpect(content().json("{\"offset\":42,\"timeout\":30,\"allowed_updates\":[\"message\"]}"))
				.andRespond(withSuccess("""
						{"ok":true,"result":[
						 {"update_id":42,"message":{"message_id":1,"date":1,"chat":{"id":-1001234567890,"type":"group"},"text":"/list"}},
						 {"update_id":43,"message":{"message_id":2,"date":1,"chat":{"id":7,"type":"private"},"sticker":{}}},
						 {"update_id":44,"edited_message":{"message_id":1,"chat":{"id":7}}}]}""", MediaType.APPLICATION_JSON));

		assertThat(client.getUpdates(42, Duration.ofSeconds(30))).containsExactly(new Update(42, -1001234567890L, "/list"),
				new Update(43, 7L, null), new Update(44, null, null));
		server.verify();
	}

	@Test
	void sendMessageSplitsLongTexts() {
		String line = "x".repeat(3000);
		server.expect(requestTo(BASE + "/sendMessage")).andExpect(content().json("{\"chat_id\":7,\"text\":\"" + line + "\"}"))
				.andRespond(withSuccess("{\"ok\":true,\"result\":{}}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(BASE + "/sendMessage")).andExpect(content().json("{\"chat_id\":7,\"text\":\"" + line + "\"}"))
				.andRespond(withSuccess("{\"ok\":true,\"result\":{}}", MediaType.APPLICATION_JSON));

		client.sendMessage(7, line + "\n" + line);
		server.verify();
	}

	@Test
	void chunksPreferLineBreaks() {
		assertThat(HttpTelegramClient.chunks("abc", 5)).containsExactly("abc");
		assertThat(HttpTelegramClient.chunks("", 5)).containsExactly(" ");
		assertThat(HttpTelegramClient.chunks("ab\ncd\nef", 5)).containsExactly("ab\ncd", "ef");
		assertThat(HttpTelegramClient.chunks("abcdefghijk", 5)).containsExactly("abcde", "fghij", "k");
	}

	@Test
	void failuresBecomeTelegramExceptionsWithoutTheToken() {
		server.expect(requestTo(BASE + "/sendMessage")).andRespond(withStatus(HttpStatus.FORBIDDEN)
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"ok\":false,\"error_code\":403,\"description\":\"Forbidden: bot was blocked by the user\"}"));
		server.expect(requestTo(BASE + "/getUpdates")).andRespond(withException(new IOException("connect timed out")));

		assertThatThrownBy(() -> client.sendMessage(7, "hi")).isInstanceOf(TelegramException.class)
				.hasMessageContaining("sendMessage failed: HTTP 403").hasMessageContaining("bot was blocked")
				.message().doesNotContain("SECRET");
		assertThatThrownBy(() -> client.getUpdates(1, Duration.ofSeconds(30))).isInstanceOf(TelegramException.class)
				.hasMessage("getUpdates failed: IOException");
	}
}
