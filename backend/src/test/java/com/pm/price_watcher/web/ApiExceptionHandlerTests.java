package com.pm.price_watcher.web;

import com.pm.price_watcher.config.CorsConfig;
import com.pm.price_watcher.config.PriceWatcherProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/** Error body conventions (ProblemDetail with a user-facing detail) and CORS for /api/**. No database needed. */
@WebMvcTest(ApiExceptionHandlerTests.ProbeController.class)
@Import({ApiExceptionHandlerTests.ProbeController.class, CorsConfig.class})
@EnableConfigurationProperties(PriceWatcherProperties.class)
class ApiExceptionHandlerTests {

	@Autowired MockMvcTester mvc;

	@Test
	void apiExceptionsMapToStatusAndDetail() {
		assertThat(mvc.get().uri("/api/probe/not-found")).hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson().extractingPath("$.detail").isEqualTo("Item 7 not found.");
		assertThat(mvc.get().uri("/api/probe/conflict")).hasStatus(HttpStatus.CONFLICT)
				.bodyJson().extractingPath("$.detail").isEqualTo("You are already watching this item.");
		assertThat(mvc.get().uri("/api/probe/bad-request")).hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson().extractingPath("$.detail").isEqualTo("Snooze for 1 to 365 whole days.");
	}

	@Test
	void invalidBodyGives400WithValidationMessage() {
		assertThat(mvc.post().uri("/api/probe/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson().extractingPath("$.detail").isEqualTo("Give it a name.");
	}

	@Test
	void malformedJsonGives400() {
		assertThat(mvc.post().uri("/api/probe/body").contentType(MediaType.APPLICATION_JSON).content("{nope"))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson().extractingPath("$.detail").isEqualTo("The request body is missing or is not valid JSON.");
	}

	@Test
	void invalidPathVariableGives400() {
		assertThat(mvc.get().uri("/api/probe/days/0")).hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson().extractingPath("$.detail").isEqualTo("Days must be 1 to 365.");
		assertThat(mvc.get().uri("/api/probe/days/abc")).hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson().extractingPath("$.detail").isEqualTo("Invalid value 'abc' for days.");
	}

	@Test
	void unexpectedErrorsHideInternals() {
		assertThat(mvc.get().uri("/api/probe/boom")).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
				.bodyJson().extractingPath("$.detail").isEqualTo("Something went wrong on the server.");
	}

	@Test
	void corsAllowsViteDevOrigin() {
		assertThat(mvc.options().uri("/api/probe/not-found")
				.header(HttpHeaders.ORIGIN, "http://localhost:5173")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH"))
				.hasStatusOk()
				.hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
		assertThat(mvc.options().uri("/api/probe/not-found")
				.header(HttpHeaders.ORIGIN, "http://evil.example")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.hasStatus(HttpStatus.FORBIDDEN);
	}

	record Body(@NotBlank(message = "Give it a name.") String name) {
	}

	/** Test-only endpoints that raise each kind of error. */
	@RestController
	static class ProbeController {

		@GetMapping("/api/probe/not-found")
		void notFound() {
			throw new NotFoundException("Item 7 not found.");
		}

		@GetMapping("/api/probe/conflict")
		void conflict() {
			throw new ConflictException("You are already watching this item.");
		}

		@GetMapping("/api/probe/bad-request")
		void badRequest() {
			throw new BadRequestException("Snooze for 1 to 365 whole days.");
		}

		@PostMapping("/api/probe/body")
		Body body(@Valid @RequestBody Body body) {
			return body;
		}

		@GetMapping("/api/probe/days/{days}")
		int days(@PathVariable @Min(value = 1, message = "Days must be 1 to 365.") @Max(365) int days) {
			return days;
		}

		@GetMapping("/api/probe/boom")
		void boom() {
			throw new IllegalStateException("internal detail");
		}
	}
}
