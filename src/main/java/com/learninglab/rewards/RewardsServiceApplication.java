package com.learninglab.rewards;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — the ENTRY POINT (start reading the project here)
 *
 * This is a normal Java main(). SpringApplication.run() does the magic:
 *   1. Starts the Spring CONTAINER, which scans this package and below
 *      for @Component/@Service/@RestController/repositories…
 *   2. Builds every bean and wires them together (dependency injection).
 *   3. AUTO-CONFIGURATION: looks at what's on the classpath and configures
 *      it — sees H2/MySQL driver → creates a DataSource; sees Hibernate →
 *      sets up JPA; sees spring-webmvc → starts embedded Tomcat (on :8888
 *      here — application.yml overrides Spring's 8080 default).
 *      This convention-over-configuration is what "Boot" means: the old
 *      world configured all of that in XML by hand.
 *
 * @SpringBootApplication = three annotations in one:
 *   @Configuration        (this class may define beans)
 *   @ComponentScan        (find beans in com.learninglab.rewards.*)
 *   @EnableAutoConfiguration (the classpath magic above)
 *
 * WHERE TO GO NEXT — one representative file per layer, in this order:
 *   domain/Member.java            entity     (JPA/Hibernate)
 *   repository/MemberRepository   queries    (Spring Data)
 *   service/RedemptionService     rules + @Transactional
 *   web/MemberController          REST API
 *   events/EventPublisher         Kafka (and why it's off by default)
 * Then follow one real request end-to-end: docs/HOW_THE_APP_WORKS.md
 * Curious how this whole project was assembled from an empty folder — and
 * what to watch for while it runs? docs/HOW_THIS_WAS_BUILT.md
 * "Why does file X exist?" → docs/FILE_MAP.md. Want to poke everything
 * yourself, test by test, with expected outputs? docs/OBSERVE_AND_LEARN.md
 * ═══════════════════════════════════════════════════════════════════════
 */
@SpringBootApplication
// Finds @ConfigurationProperties classes (events/AppKafkaProperties) and
// binds them from application.yml — the typed alternative to @Value.
@ConfigurationPropertiesScan
public class RewardsServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(RewardsServiceApplication.class, args);
	}

}
