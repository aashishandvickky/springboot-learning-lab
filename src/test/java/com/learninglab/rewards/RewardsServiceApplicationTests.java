package com.learninglab.rewards;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — the "smoke test" every Spring Boot project has
 *
 * @SpringBootTest boots the ENTIRE application (all beans, real wiring,
 * H2 database) inside the test JVM. The one empty test then asserts just
 * this: "the context loads" — i.e. every @Autowired dependency could be
 * satisfied, no config is broken, no two beans clash.
 *
 * Why an EMPTY method is still valuable: most wiring mistakes (missing
 * bean, bad property, circular dependency) explode at STARTUP, not when a
 * request arrives. This test catches all of those in `./mvnw test` before
 * you even run the app. Spring Initializr generates it for every project.
 *
 * Interview: @SpringBootTest = heavyweight full-context test; contrast
 * with slice tests like @DataJpaTest (see MemberRepositoryTest), which
 * start only one layer and run much faster.
 * ═══════════════════════════════════════════════════════════════════════
 */
@SpringBootTest
class RewardsServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
