package com.pm.price_watcher;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// Needs the local Postgres with db/schema.sql applied (Hibernate validates the entities against it).
@SpringBootTest
@ActiveProfiles("local")
class PriceWatcherApplicationTests {

	@Test
	void contextLoads() {
	}

}
