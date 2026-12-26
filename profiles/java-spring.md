# Java / Spring Boot Stack Profile

This is the active stack profile for LeaveDesk. Coding agents must follow these
conventions when creating or changing application code.

## Stack

- Java 21
- Spring Boot 3
- Maven
- Spring Data JPA
- PostgreSQL
- Flyway for database migrations
- Spring Security with JWT roles: `EMPLOYEE`, `MANAGER`, and `HR`
- JUnit 5 and Mockito
- Testcontainers
- Docker

## Package layout

Use the base package `com.leavedesk.<module>` and organize each module into:

```text
com.leavedesk.<module>
├── api
├── service
├── domain
└── repository
```

## Conventions

- Use constructor injection for dependencies.
- Use Java records for DTOs.
- Do not use Lombok.
- Validate request data with Jakarta Bean Validation.
- Handle errors globally and return RFC 7807 problem details.

## Testing

- Write unit tests for services.
- Test controllers with `@WebMvcTest`.
- Test repositories with Testcontainers.
- Maintain at least 80% line coverage for services.

## Build and run

Run these commands from the project root:

```sh
mvn verify
mvn spring-boot:run
docker compose up -d
```

## Commit format

Use `SCRUM-<n>: <imperative summary>`, for example: `SCRUM-5: Add leave type API`.
