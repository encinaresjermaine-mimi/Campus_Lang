package campus_lostlink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the Campus LostLink Spring Boot application.
 *
 * OOP Principle: Abstraction — Spring Boot hides the complexity of server
 * setup, dependency injection, and auto-configuration behind this single
 * annotation-driven entry point.
 */
@SpringBootApplication
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }
}
