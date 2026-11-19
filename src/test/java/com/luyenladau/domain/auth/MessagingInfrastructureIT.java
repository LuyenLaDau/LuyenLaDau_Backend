package com.luyenladau.domain.auth;

import com.luyenladau.common.enums.*;
import com.luyenladau.common.enums.Role;
import com.luyenladau.config.*;
import com.luyenladau.domain.auth.entity.*;
import com.luyenladau.domain.auth.repository.*;
import com.luyenladau.domain.auth.service.*;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import com.luyenladau.common.exception.*;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Explicit integration test: mvn -Dtest=MessagingInfrastructureIT test. Requires RabbitMQ + Redis. */
@SpringBootTest(classes=MessagingInfrastructureIT.Config.class, webEnvironment=SpringBootTest.WebEnvironment.NONE,
        properties={"spring.datasource.driver-class-name=org.h2.Driver", "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.jpa.show-sql=false", "jwt.secret=c3VwZXItc2VjcmV0LXRlc3Qta2V5LXdpdGgtYXQtbGVhc3QtMzItYnl0ZXM=",
                "spring.mail.host=127.0.0.1", "spring.mail.username=fixture@example.test", "spring.mail.password=fixture-only",
                "spring.mail.properties.mail.smtp.auth=false", "spring.mail.properties.mail.smtp.starttls.enable=false",
                "spring.mail.properties.mail.smtp.starttls.required=false", "logging.level.root=WARN"})
@DirtiesContext
class MessagingInfrastructureIT {
    private static final String RUN = UUID.randomUUID().toString();
    private static final SmtpFixture SMTP = new SmtpFixture();
    @Configuration @EnableAutoConfiguration @EntityScan(basePackageClasses=User.class)
    @EnableJpaRepositories(basePackageClasses=UserRepository.class)
    @Import({AuthService.class, AccountService.class, RefreshTokenService.class, JwtService.class,
            AccountMailService.class, AccountEmailDelivery.class, AccountEmailPublisher.class,
            AccountEmailConsumer.class, AccountMessagingConfig.class, RedisRateLimiter.class, PasswordResetOtp.class})
    static class Config {
        @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(4); }
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:messaging-" + RUN + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.rabbitmq.host", () -> System.getProperty("it.rabbitmq.host", "localhost"));
        registry.add("spring.rabbitmq.port", () -> System.getProperty("it.rabbitmq.port", "5672"));
        registry.add("spring.rabbitmq.username", () -> System.getProperty("it.rabbitmq.username", "luyenladau"));
        registry.add("spring.rabbitmq.password", () -> System.getProperty("it.rabbitmq.password", "luyenladau-local"));
        registry.add("spring.rabbitmq.virtual-host", () -> System.getProperty("it.rabbitmq.vhost", "/"));
        registry.add("app.mail.queue", () -> "lld-test-mail-" + RUN);
        registry.add("app.rate-limit.prefix", () -> "lld-test:" + RUN + ":");
        registry.add("spring.data.redis.host", () -> System.getProperty("it.redis.host", "localhost"));
        registry.add("spring.data.redis.port", () -> System.getProperty("it.redis.port", "6379"));
        registry.add("spring.mail.port", SMTP::port);
    }
    @Autowired AccountService accounts;
    @Autowired AuthService auth;
    @Autowired PasswordResetOtp resetOtp;
    @Autowired AccountEmailPublisher publisher;
    @Autowired AccountEmailJobRepository jobs;
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository tokens;
    @Autowired RabbitTemplate rabbit;
    @Autowired RedisRateLimiter limits;
    @Autowired StringRedisTemplate redis;
    @Autowired org.springframework.core.env.Environment environment;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;
    @SpyBean AccountMailService mail;
    @SpyBean AccountEmailDelivery delivery;
    @MockBean GoogleOAuth2Service google;
    private User user;
    @BeforeEach void prepare() {
        jobs.deleteAll(); tokens.deleteAll(); users.deleteAll(); SMTP.messages.clear();
        user = users.save(User.builder().email("recipient@example.test").username("fixture")
                .password(new BCryptPasswordEncoder(4).encode("Password123!"))
                .role(Role.USER).authProvider(AuthProvider.LOCAL).build());
    }
    @AfterAll static void closeSmtp() throws IOException { SMTP.close(); }
    @AfterAll static void deleteTestQueue(@Autowired RabbitAdmin admin, @Autowired org.springframework.core.env.Environment environment) {
        admin.deleteQueue(environment.getRequiredProperty("app.mail.queue"));
    }

    @Test void databaseOutboxPassesThroughRealRabbitMqToSmtpAndDuplicateEventIsIgnored() throws Exception {
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        publisher.publish(job.getId());
        String raw = SMTP.messages.poll(20, TimeUnit.SECONDS); assertNotNull(raw, "RabbitMq consumer must deliver to SMTP fixture");
        var mime = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
        String body = mime.getContent().toString();
        assertFalse(body.contains("/reset-password#token="));
        var match = Pattern.compile("(?m)^([0-9]{6})\\r?$").matcher(body); assertTrue(match.find());
        String token = match.group(1);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(0, jobs.count());
            var saved = users.findById(user.getId()).orElseThrow();
            assertTrue(resetOtp.matches(user.getId(), saved.getPasswordResetNonce(), token, saved.getPasswordResetHash()));
        });
        rabbit.convertAndSend("", environment.getRequiredProperty("app.mail.queue"), job.getId() + ":" + job.getRevision());
        verify(delivery, timeout(10000).times(2)).deliver(job.getId(), job.getRevision());
        assertNull(SMTP.messages.poll(500, TimeUnit.MILLISECONDS));
        verify(mail, times(1)).send(anyString(), any(), anyString());
    }
    @Test void smtpFailureIsRetriedThroughANewRabbitMqEventWithANewRevision() throws Exception {
        doThrow(new org.springframework.mail.MailSendException("fixture temporary SMTP failure"))
                .doCallRealMethod().when(mail).send(anyString(), any(), anyString());
        accounts.requestVerification(user.getId()); var original = jobs.findAll().getFirst(); publisher.publish(original.getId());
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertEquals(1, jobs.findById(original.getId()).orElseThrow().getAttempts()));
        var retry = jobs.findById(original.getId()).orElseThrow(); assertNotEquals(original.getRevision(), retry.getRevision());
        assertNull(retry.getDispatchedUntil()); assertNull(users.findById(user.getId()).orElseThrow().getEmailVerificationHash());
        retry.setNextAttemptAt(Instant.now().minusSeconds(1)); jobs.save(retry); publisher.publish(retry.getId());
        assertNotNull(SMTP.messages.poll(20, TimeUnit.SECONDS));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(0, jobs.count()); assertNotNull(users.findById(user.getId()).orElseThrow().getEmailVerificationHash());
        });
    }
    @Test void registrationStaysPendingUntilTheOtpDeliveredThroughRabbitMqAndSmtpIsVerified() throws Exception {
        var registration = auth.register(com.luyenladau.common.dto.request.auth.RegisterRequest.builder()
                .email("new-registration@example.test").username("new_registration").password("Password123!").build());
        assertTrue(registration.verificationRequired()); assertEquals(0, tokens.count());
        var pending = users.findByEmail(registration.email()).orElseThrow(); assertTrue(pending.isRegistrationPending());
        var job = jobs.findByUserIdAndPurpose(pending.getId(), AccountEmailJob.Purpose.VERIFY_EMAIL).orElseThrow();
        publisher.publish(job.getId()); String raw = SMTP.messages.poll(20, TimeUnit.SECONDS); assertNotNull(raw);
        var mime = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
        String body = mime.getContent().toString(); assertFalse(body.contains("#token="));
        var match = Pattern.compile("(?m)^([0-9]{6})\\r?$").matcher(body); assertTrue(match.find()); String code = match.group(1);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(0, jobs.count()));
        accounts.verifyEmail(new com.luyenladau.common.dto.request.auth.AccountRequests.EmailOtp(registration.email(), code));
        var saved = users.findById(pending.getId()).orElseThrow(); assertTrue(saved.isEmailVerified()); assertFalse(saved.isRegistrationPending());
        assertNotNull(auth.login(com.luyenladau.common.dto.request.auth.LoginRequest.builder().identifier(registration.email()).password("Password123!").build()).getAccessToken());
    }
    @Test void redisLimitIsSharedBetweenIndependentConnectionsAndExpires() {
        String identity = UUID.randomUUID().toString(); Duration window = Duration.ofSeconds(2);
        var connection = new LettuceConnectionFactory(environment.getRequiredProperty("spring.data.redis.host"),
                environment.getRequiredProperty("spring.data.redis.port", Integer.class)); connection.afterPropertiesSet();
        try {
            var other = new RedisRateLimiter(new StringRedisTemplate(connection), environment.getRequiredProperty("app.rate-limit.prefix"));
            assertEquals(0, limits.check("shared", identity, 2, window));
            assertEquals(0, other.check("shared", identity, 2, window));
            assertTrue(limits.check("shared", identity, 2, window) > 0);
            assertTrue(other.check("shared", identity, 2, window) > 0);
            assertEquals(0, other.check("another-bucket", identity, 2, window));
            await().atMost(Duration.ofSeconds(5)).until(() -> other.check("shared", identity, 2, window) == 0);
        } finally { connection.destroy(); }
    }
    @Test void concurrentRedisRequestsCannotExceedTheLimitOrCreateKeysWithoutExpiry() throws Exception {
        String identity = UUID.randomUUID().toString(); var pool = Executors.newFixedThreadPool(12);
        try {
            List<Callable<Long>> requests = new ArrayList<>();
            for (int i = 0; i < 80; i++) requests.add(() -> limits.check("parallel", identity, 20, Duration.ofSeconds(30)));
            int allowed = 0; for (var result : pool.invokeAll(requests)) if (result.get() == 0) allowed++;
            assertEquals(20, allowed);
            var keys = redis.keys(environment.getRequiredProperty("app.rate-limit.prefix") + "parallel:*");
            assertNotNull(keys); assertEquals(1, keys.size()); assertTrue(redis.getExpire(keys.iterator().next()) > 0);
        } finally { pool.shutdownNow(); }
    }
    @Test void unreachableRabbitMqLeavesTheDatabaseOutboxAvailableForRecovery() {
        var factory = new CachingConnectionFactory("127.0.0.1", 1);
        factory.setConnectionTimeout(1000);
        try {
            var unavailable = new AccountEmailPublisher(jobs, users, new RabbitTemplate(factory));
            org.springframework.test.util.ReflectionTestUtils.setField(unavailable, "queue", environment.getRequiredProperty("app.mail.queue"));
            accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
            assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> unavailable.publish(job.getId())));
            var saved = jobs.findById(job.getId()).orElseThrow(); assertNull(saved.getDispatchedUntil()); assertEquals(0, saved.getAttempts());
            assertTrue(jobs.readyIds(Instant.now(), org.springframework.data.domain.PageRequest.of(0, 10)).contains(job.getId()));
            verify(mail, never()).send(anyString(), any(), anyString());
        } finally { factory.destroy(); }
    }
    @Test void unroutableMessageLeavesTheDatabaseOutboxAvailableForRecovery() {
        var unroutable = new AccountEmailPublisher(jobs, users, rabbit);
        org.springframework.test.util.ReflectionTestUtils.setField(unroutable, "queue", "lld-missing-" + RUN);
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> unroutable.publish(job.getId())));
        assertNull(jobs.findById(job.getId()).orElseThrow().getDispatchedUntil());
        verify(mail, never()).send(anyString(), any(), anyString());
    }
    @Test void malformedMessageDoesNotBlockTheNextValidJob() throws Exception {
        rabbit.convertAndSend("", environment.getRequiredProperty("app.mail.queue"), "invalid-event");
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        publisher.publish(job.getId());
        assertNotNull(SMTP.messages.poll(20, TimeUnit.SECONDS));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(0, jobs.count()));
        verify(mail, times(1)).send(anyString(), any(), anyString());
    }
    @Test void temporaryConsumerFailureRetriesBeforeAcknowledgingTheJob() throws Exception {
        doThrow(new IllegalStateException("fixture temporary database failure"))
                .doThrow(new IllegalStateException("fixture temporary database failure"))
                .doCallRealMethod().when(delivery).deliver(anyLong(), anyString());
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        publisher.publish(job.getId());
        assertNotNull(SMTP.messages.poll(20, TimeUnit.SECONDS));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(0, jobs.count()));
        verify(delivery, times(3)).deliver(job.getId(), job.getRevision());
        verify(mail, times(1)).send(anyString(), any(), anyString());
    }
    @Test void unreachableRedisDoesNotAllowSensitiveRequestsThrough() {
        var client = LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(300))
                .clientOptions(io.lettuce.core.ClientOptions.builder().socketOptions(
                        io.lettuce.core.SocketOptions.builder().connectTimeout(Duration.ofMillis(300)).build()).build()).build();
        var connection = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 1), client); connection.afterPropertiesSet();
        try {
            var unavailable = new RedisRateLimiter(new StringRedisTemplate(connection), "lld-test-unavailable:");
            var error = assertThrows(AppException.class, () -> unavailable.check("auth", "client", 40, Duration.ofMinutes(5)));
            assertEquals(ErrorCode.RATE_LIMIT_UNAVAILABLE, error.getErrorCode());
        } finally { connection.destroy(); }
    }

    /** Local SMTP sink. No connection to Gmail and no real credentials are used. */
    private static class SmtpFixture implements AutoCloseable {
        private final ServerSocket server;
        private final ExecutorService worker = Executors.newSingleThreadExecutor();
        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        SmtpFixture() {
            try { server = new ServerSocket(0, 10, InetAddress.getLoopbackAddress()); }
            catch (IOException error) { throw new UncheckedIOException(error); }
            worker.submit(() -> {
                while (!server.isClosed()) {
                    try (var client = server.accept()) { handle(client); }
                    catch (IOException error) { if (!server.isClosed()) throw new UncheckedIOException(error); }
                }
            });
        }
        int port() { return server.getLocalPort(); }
        private void handle(Socket socket) throws IOException {
            socket.setSoTimeout(10000);
            var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            var output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            reply(output, "220 localhost fixture");
            for (String line; (line = input.readLine()) != null;) {
                if (line.startsWith("DATA")) {
                    reply(output, "354 End with a dot"); var raw = new StringBuilder();
                    while ((line = input.readLine()) != null && !line.equals(".")) raw.append(line.startsWith("..") ? line.substring(1) : line).append("\r\n");
                    messages.add(raw.toString()); reply(output, "250 accepted");
                } else if (line.startsWith("QUIT")) { reply(output, "221 bye"); return; }
                else reply(output, "250 localhost");
            }
        }
        private void reply(BufferedWriter output, String text) throws IOException { output.write(text + "\r\n"); output.flush(); }
        public void close() throws IOException { server.close(); worker.shutdownNow(); }
    }
}
