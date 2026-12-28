package com.clubee.server.modules.notification;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class FakeFcm implements AutoCloseable {

	public static final String PROJECT_ID = "clubee-test";

	public static final String ACCESS_TOKEN = "fake-access-token";

	public static final Reply UNREGISTERED = Reply.error(404, "NOT_FOUND", "UNREGISTERED", "");

	public static final Reply UNAVAILABLE = Reply.error(503, "UNAVAILABLE", "UNAVAILABLE", "");

	private static final String PRIVATE_KEY = newPrivateKey();

	private final JsonMapper jsonMapper = new JsonMapper();

	private final ExecutorService workers = Executors.newCachedThreadPool();

	private final HttpServer server;

	private final List<Request> requests = new CopyOnWriteArrayList<>();

	private final Map<String, Reply> replies = new ConcurrentHashMap<>();

	private final AtomicInteger accessTokenRequests = new AtomicInteger();

	private volatile boolean refusingKey;

	public FakeFcm() {
		try {
			server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		server.createContext("/token", this::grantAccessToken);
		server.createContext("/v1/", this::receive);
		server.setExecutor(workers);
		server.start();
	}

	public String url() {
		return "http://localhost:" + server.getAddress().getPort();
	}

	public String serviceAccount() {
		return encode(Map.of("project_id", PROJECT_ID));
	}

	public String serviceAccountWithoutProject() {
		return encode(Map.of());
	}

	public void reply(String deviceToken, Reply reply) {
		replies.put(deviceToken, reply);
	}

	public void refuseKey() {
		refusingKey = true;
	}

	public int accessTokenRequests() {
		return accessTokenRequests.get();
	}

	public List<Request> requests() {
		return requests;
	}

	public List<JsonNode> messagesTo(String deviceToken) {
		return requests.stream()
			.map(request -> request.body().path("message"))
			.filter(message -> message.path("token").asString("").equals(deviceToken))
			.toList();
	}

	@Override
	public void close() {
		server.stop(0);
		workers.shutdownNow();
	}

	private String encode(Map<String, String> extra) {
		Map<String, String> key = new HashMap<>(extra);
		key.put("type", "service_account");
		key.put("private_key_id", "fake-key");
		key.put("private_key", PRIVATE_KEY);
		key.put("client_email", "push@clubee-test.iam.gserviceaccount.com");
		key.put("client_id", "1");
		key.put("token_uri", url() + "/token");
		return Base64.getEncoder().encodeToString(jsonMapper.writeValueAsBytes(key));
	}

	private void grantAccessToken(HttpExchange exchange) throws IOException {
		exchange.getRequestBody().readAllBytes();
		accessTokenRequests.incrementAndGet();
		if (refusingKey) {
			respond(exchange, 503, "{\"error\": \"temporarily_unavailable\"}");
			return;
		}
		respond(exchange, 200, "{\"access_token\": \"" + ACCESS_TOKEN
			+ "\", \"token_type\": \"Bearer\", \"expires_in\": 3600}");
	}

	private void receive(HttpExchange exchange) throws IOException {
		byte[] raw = exchange.getRequestBody().readAllBytes();
		JsonNode body = jsonMapper.readTree(raw);
		requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
			exchange.getRequestHeaders().getFirst("Authorization"), raw.length, body));
		Reply reply = replies.getOrDefault(body.path("message").path("token").asString(""), Reply.OK);
		reply.before().run();
		if (reply.retryAfter() != null) {
			exchange.getResponseHeaders().add("Retry-After", reply.retryAfter());
		}
		respond(exchange, reply.status(), reply.body());
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	private static String newPrivateKey() {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			String key = Base64.getMimeEncoder(64, new byte[] {'\n'})
				.encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
			return "-----BEGIN PRIVATE KEY-----\n" + key + "\n-----END PRIVATE KEY-----\n";
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	public record Request(String method, String path, String authorization, int size, JsonNode body) {
	}

	public record Reply(int status, String body, String retryAfter, Runnable before) {

		private static final Reply OK = new Reply(200, "{\"name\": \"projects/clubee-test/messages/1\"}", null, () -> {
		});

		public static Reply raw(int status, String body) {
			return new Reply(status, body, null, () -> {
			});
		}

		public static Reply error(int status, String googleStatus, String fcmCode, String moreDetails) {
			return error(status, googleStatus, fcmCode, moreDetails, "Lỗi thử");
		}

		public static Reply error(int status, String googleStatus, String fcmCode, String moreDetails, String message) {
			return raw(status, """
				{"error": {"code": %d, "message": "%s", "status": "%s", "details": [
				  {"@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError", "errorCode": "%s"}%s]}}
				""".formatted(status, message, googleStatus, fcmCode, moreDetails));
		}

		public static Reply okAfter(Runnable before) {
			return new Reply(OK.status(), OK.body(), null, before);
		}

		public Reply retryAfter(String value) {
			return new Reply(status, body, value, before);
		}

	}

}
