package com.pm.price_watcher.telegram;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.pm.price_watcher.config.PriceWatcherProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Bot API over plain HTTPS (https://api.telegram.org/bot&lt;token&gt;/method, JSON bodies). Exceptions are rewrapped
 * without the request url, because the url contains the token.
 */
@Component
@Conditional(TelegramBotCondition.class)
public class HttpTelegramClient implements TelegramClient {

	static final String API = "https://api.telegram.org/bot";
	/** Telegram rejects longer texts. */
	static final int MAX_MESSAGE_LENGTH = 4096;
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	/** sendMessage runs on the checking thread (alerts), so keep it short. */
	private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);
	/** Extra read time on top of the long-poll wait. */
	private static final Duration POLL_GRACE = Duration.ofSeconds(15);

	private final RestClient poll;
	private final RestClient send;

	@Autowired
	public HttpTelegramClient(PriceWatcherProperties properties) {
		this(client(properties.telegram().token(), TelegramPollerImpl.POLL_TIMEOUT.plus(POLL_GRACE)),
				client(properties.telegram().token(), SEND_TIMEOUT));
	}

	/** Tests pass clients bound to a mock server. */
	HttpTelegramClient(RestClient poll, RestClient send) {
		this.poll = poll;
		this.send = send;
	}

	@Override
	public List<Update> getUpdates(long offset, Duration timeout) {
		List<RawUpdate> updates = call(poll, "getUpdates",
				Map.of("offset", offset, "timeout", timeout.toSeconds(), "allowed_updates", List.of("message")),
				new ParameterizedTypeReference<ApiResponse<List<RawUpdate>>>() {
				});
		return updates.stream().map(u -> u.message() == null
				? new Update(u.updateId(), null, null)
				: new Update(u.updateId(), u.message().chat().id(), u.message().text())).toList();
	}

	@Override
	public void sendMessage(long chatId, String text) {
		for (String chunk : chunks(text, MAX_MESSAGE_LENGTH)) {
			call(send, "sendMessage", Map.of("chat_id", chatId, "text", chunk), new ParameterizedTypeReference<ApiResponse<Object>>() {
			});
		}
	}

	/** Splits at line breaks where possible so each part is at most {@code max} chars; never returns an empty part. */
	static List<String> chunks(String text, int max) {
		List<String> parts = new ArrayList<>();
		String rest = text.isEmpty() ? " " : text;
		while (rest.length() > max) {
			int cut = rest.lastIndexOf('\n', max);
			cut = cut > 0 ? cut : max;
			parts.add(rest.substring(0, cut));
			rest = rest.substring(rest.charAt(cut) == '\n' ? cut + 1 : cut);
		}
		if (!rest.isEmpty()) {
			parts.add(rest);
		}
		return parts;
	}

	private static <T> T call(RestClient client, String method, Map<String, Object> body,
			ParameterizedTypeReference<ApiResponse<T>> responseType) {
		ApiResponse<T> response;
		try {
			response = client.post().uri("/{method}", method).contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
					.body(responseType);
		} catch (RestClientResponseException e) {
			throw new TelegramException(method + " failed: HTTP " + e.getStatusCode().value() + " " + e.getResponseBodyAsString());
		} catch (RestClientException e) {
			// the message would include the url, i.e. the token: keep only the cause type
			throw new TelegramException(method + " failed: " + rootCause(e));
		}
		if (response == null || !response.ok() || response.result() == null) {
			throw new TelegramException(method + " failed: " + (response == null ? "empty response" : response.description()));
		}
		return response.result();
	}

	private static String rootCause(Throwable e) {
		Throwable root = e;
		while (root.getCause() != null) {
			root = root.getCause();
		}
		return root == e ? e.getClass().getSimpleName() : root.getClass().getSimpleName();
	}

	private static RestClient client(String token, Duration readTimeout) {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		factory.setReadTimeout(readTimeout);
		return RestClient.builder().baseUrl(API + token.strip()).requestFactory(factory).build();
	}

	/** Bot API envelope: {"ok": true, "result": ...} or {"ok": false, "description": "..."}. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record ApiResponse<T>(boolean ok, @Nullable T result, @Nullable String description) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record RawUpdate(@JsonProperty("update_id") long updateId, @Nullable RawMessage message) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record RawMessage(RawChat chat, @Nullable String text) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record RawChat(long id) {
	}
}
