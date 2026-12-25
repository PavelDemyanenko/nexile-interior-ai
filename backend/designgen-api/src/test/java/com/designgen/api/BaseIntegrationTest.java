package com.designgen.api;

import java.net.URI;
import java.time.LocalDateTime;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;

@Slf4j
@SpringBootTest(webEnvironment = WebEnvironment.MOCK)
@ActiveProfiles("test")
public abstract class BaseIntegrationTest {

    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:15-alpine"))
            .withDatabaseName("design_gen")
            .withUsername("design")
            .withPassword("design123");

    static final LocalStackContainer localStack = new LocalStackContainer(
            DockerImageName.parse("localstack/localstack:3.0"))
            .withServices(LocalStackContainer.Service.SQS, LocalStackContainer.Service.S3);

    static final GenericContainer<?> redis = new GenericContainer<>(
            DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    static {
        postgres.start();
        localStack.start();
        redis.start();
        runLiquibase();
    }

    private static void runLiquibase() {
        log.info("Running Liquibase migrations manually...");
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(postgres.getJdbcUrl());
        hikariConfig.setUsername(postgres.getUsername());
        hikariConfig.setPassword(postgres.getPassword());
        hikariConfig.setMaximumPoolSize(2);
        DataSource ds = new HikariDataSource(hikariConfig);
        try (var conn = ds.getConnection()) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(conn));
            try (Liquibase liquibase = new Liquibase(
                    "db/changelog/master.xml",
                    new ClassLoaderResourceAccessor(),
                    database)) {
                liquibase.update(new Contexts("test"));
                log.info("Liquibase migrations completed.");
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to run Liquibase migrations", e);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);

        registry.add("queue.provider", () -> "yandex-mq");
        registry.add("queue.yandex.endpoint", () -> localStack.getEndpoint().toString());
        registry.add("queue.yandex.region", () -> "us-east-1");
        registry.add("queue.yandex.access-key", () -> "test-key");
        registry.add("queue.yandex.secret-key", () -> "test-secret");
        registry.add("design.task.queue", () -> "design-queue");

        registry.add("storage.provider", () -> "s3");
        registry.add("storage.auth-mode", () -> "static-key");
        registry.add("storage.endpoint", () -> localStack.getEndpoint().toString());
        registry.add("storage.access-key", () -> "test-key");
        registry.add("storage.secret-key", () -> "test-secret");
        registry.add("storage.bucket", () -> "designs");
        registry.add("storage.region", () -> "us-east-1");

        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> String.valueOf(redis.getMappedPort(6379)));

        registry.add("design.langgraph4j.checkpoint-saver.host", postgres::getHost);
        registry.add("design.langgraph4j.checkpoint-saver.port", () -> String.valueOf(postgres.getMappedPort(5432)));
        registry.add("design.langgraph4j.checkpoint-saver.database", postgres::getDatabaseName);
        registry.add("design.langgraph4j.checkpoint-saver.username", postgres::getUsername);
        registry.add("design.langgraph4j.checkpoint-saver.password", postgres::getPassword);
    }

    @BeforeAll
    static void initCloudResources() {
        URI endpoint = localStack.getEndpoint();
        StaticCredentialsProvider creds = StaticCredentialsProvider.create(
                AwsBasicCredentials.create("test-key", "test-secret"));
        Region region = Region.US_EAST_1;

        S3Client s3 = S3Client.builder()
                .endpointOverride(endpoint)
                .region(region)
                .credentialsProvider(creds)
                .forcePathStyle(true)
                .build();
        s3.createBucket(CreateBucketRequest.builder().bucket("designs").build());
        s3.close();

        SqsClient sqs = SqsClient.builder()
                .endpointOverride(endpoint)
                .region(region)
                .credentialsProvider(creds)
                .build();
        sqs.createQueue(CreateQueueRequest.builder()
                .queueName("design-queue")
                .attributes(java.util.Map.of(
                        software.amazon.awssdk.services.sqs.model.QueueAttributeName.VISIBILITY_TIMEOUT,
                        "300"))
                .build());
        sqs.createQueue(CreateQueueRequest.builder()
                .queueName("designgen-relax-queue")
                .attributes(java.util.Map.of(
                        software.amazon.awssdk.services.sqs.model.QueueAttributeName.VISIBILITY_TIMEOUT,
                        "900"))
                .build());
        sqs.close();

        log.info("LocalStack resources initialized: S3 bucket=designs, SQS queues=design-queue, designgen-relax-queue");
    }

    @Autowired
    protected WebApplicationContext webApplicationContext;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected MockMvcTester mockMvcTester;

    @BeforeEach
    void setUpMockMvc() {
        mockMvcTester = MockMvcTester.from(webApplicationContext, builder ->
                builder.apply(SecurityMockMvcConfigurers.springSecurity()).build());
    }

    protected void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM designgen.task_step_timings");
        jdbcTemplate.execute("DELETE FROM designgen.task_metadata");
        jdbcTemplate.execute("DELETE FROM designgen.design_task");
        jdbcTemplate.execute("DELETE FROM designgen.design_generation");
        jdbcTemplate.execute("DELETE FROM designgen.credit_transaction");
        jdbcTemplate.execute("DELETE FROM designgen.credit_account");
        jdbcTemplate.execute("DELETE FROM designgen.subscription");
        jdbcTemplate.execute("DELETE FROM designgen.purchase");
        jdbcTemplate.execute("DELETE FROM designgen.device_token");
        jdbcTemplate.execute("DELETE FROM designgen.refresh_token");
        // Cascades to designgen.user_roles (FK ON DELETE CASCADE). This also removes the
        // 'test-user-1' row data-test.xml seeds once at suite startup - MockCurrentUserProvider
        // hardcodes that same id as "the current user", so leaving it in place between tests
        // made a fresh account genuinely unreachable in any test in this class (see
        // ManualGenerationFlowIntegrationTest, which needs both "no account" and "fresh account"
        // states); every other test that needs an account already calls insertTestUser() itself.
        jdbcTemplate.execute("DELETE FROM designgen.app_user");
        jdbcTemplate.execute("DELETE FROM lg4jcheckpoint");
        jdbcTemplate.execute("DELETE FROM lg4jthread");
    }

    protected void insertTestUser(String userId, String email, String username, String... roles) {
        jdbcTemplate.update(
                "INSERT INTO designgen.app_user (user_id, email, username, active, email_verified) " +
                        "VALUES (?, ?, ?, true, true) " +
                        "ON CONFLICT (user_id) DO NOTHING",
                userId, email, username);
        for (String role : roles) {
            jdbcTemplate.update(
                    "INSERT INTO designgen.user_roles (user_id, role) VALUES (?, ?) " +
                            "ON CONFLICT DO NOTHING",
                    userId, role);
        }
    }

    protected void insertCreditAccount(String userId, int balance) {
        jdbcTemplate.update(
                "INSERT INTO designgen.credit_account (user_id, balance, version) " +
                        "VALUES (?, ?, 0) " +
                        "ON CONFLICT (user_id) DO UPDATE SET balance = EXCLUDED.balance",
                userId, balance);
    }

    protected void insertSubscription(String userId, String plan, int creditsPerMonth,
                                       int creditsUsed, int fastUsed) {
        jdbcTemplate.update(
                "INSERT INTO designgen.subscription " +
                        "(user_id, plan, status, credits_per_month, credits_used_this_month, " +
                        " fast_generations_used_this_month, current_period_start, current_period_end) " +
                        "VALUES (?, ?, 'ACTIVE', ?, ?, ?, NOW(), NOW() + INTERVAL '30 days') " +
                        "ON CONFLICT (user_id) DO UPDATE SET " +
                        " plan = EXCLUDED.plan, " +
                        " credits_per_month = EXCLUDED.credits_per_month, " +
                        " credits_used_this_month = EXCLUDED.credits_used_this_month, " +
                        " fast_generations_used_this_month = EXCLUDED.fast_generations_used_this_month",
                userId, plan, creditsPerMonth, creditsUsed, fastUsed);
    }

    protected String insertDesignTask(String taskId, String userId, String status,
                                        String resolution, String mode) {
        jdbcTemplate.update(
                "INSERT INTO designgen.design_task " +
                        "(task_id, user_id, status, resolution, mode, image_path, total_steps, started_at) " +
                        "VALUES (?, ?, ?, ?, ?, '/test/image.jpg', 6, NOW())",
                taskId, userId, status, resolution, mode);
        return taskId;
    }

    protected int getCreditBalance(String userId) {
        Integer balance = jdbcTemplate.query(
                "SELECT balance FROM designgen.credit_account WHERE user_id = ?",
                (rs, rowNum) -> rs.getInt("balance"),
                userId).stream().findFirst().orElse(-1);
        return balance;
    }

    protected String getTaskStatus(String taskId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM designgen.design_task WHERE task_id = ?",
                String.class, taskId);
    }

    protected int getTaskCountForUser(String userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM designgen.design_task WHERE user_id = ?",
                Integer.class, userId);
        return count != null ? count : 0;
    }

    protected int getGalleryCountForUser(String userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM designgen.design_generation WHERE user_id = ?",
                Integer.class, userId);
        return count != null ? count : 0;
    }

    protected int getSubscriptionCreditsUsed(String userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT credits_used_this_month FROM designgen.subscription WHERE user_id = ?",
                Integer.class, userId);
        return count != null ? count : 0;
    }

    protected int getSubscriptionFastUsed(String userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT fast_generations_used_this_month FROM designgen.subscription WHERE user_id = ?",
                Integer.class, userId);
        return count != null ? count : 0;
    }
}
