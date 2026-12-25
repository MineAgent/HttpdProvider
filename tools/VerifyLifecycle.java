// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

import com.example.httpd.HttpdProvider;
import com.example.httpd.LaunchOptions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Standalone check of the manual lifecycle and the --httpd-port launch argument. No Minecraft
 * classes are needed, so this runs off-game with only HttpdProvider, PathHandler and LaunchOptions.
 */
public final class VerifyLifecycle {
	private static final HttpClient CLIENT = HttpClient.newHttpClient();
	private static int failures;

	public static void main(String[] args) throws Exception {
		int p1 = freePort();
		int p2 = freePort();
		int p3 = freePort();
		int p4 = freePort();

		HttpdProvider.register("/probe", "Lifecycle probe",
				List.of(new HttpdProvider.Endpoint("GET", "/probe/", "probe")),
				(exchange, path) -> {
					byte[] body = ("probe " + path + "\n").getBytes(StandardCharsets.UTF_8);
					exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
					exchange.sendResponseHeaders(200, body.length);
					try (var out = exchange.getResponseBody()) {
						out.write(body);
					}
				});

		check("registration alone leaves the server stopped",
				!HttpdProvider.isRunning() && HttpdProvider.listeningPort() == -1);

		check("start(port) listens on that port", HttpdProvider.start(p1)
				&& HttpdProvider.isRunning() && HttpdProvider.listeningPort() == p1);
		check("a prefix registered before start is mounted", body(p1, "/probe/").equals("probe /\n"));

		HttpdProvider.stop();
		check("stop() clears the listener", !HttpdProvider.isRunning() && HttpdProvider.listeningPort() == -1);
		check("stopping really closes the port", !reachable(p1));
		check("start() after stop reuses the selected port and keeps registrations",
				HttpdProvider.start() && HttpdProvider.listeningPort() == p1
						&& body(p1, "/probe/x").equals("probe /x\n"));

		check("setPort() while listening switches ports", HttpdProvider.setPort(p2)
				&& HttpdProvider.isRunning() && HttpdProvider.listeningPort() == p2
				&& HttpdProvider.port() == p2);
		check("the old port is closed after switching", !reachable(p1));
		check("registered endpoints survive a port switch", body(p2, "/probe/").equals("probe /\n"));
		check("the index on the new port shows the new address",
				body(p2, "/").contains(":" + p2));

		try (ServerSocket occupied = new ServerSocket()) {
			occupied.bind(new InetSocketAddress(HttpdProvider.HOST, p3));
			check("a failed switch reports failure", !HttpdProvider.setPort(p3));
			check("a failed switch keeps the old listener and selected port",
					HttpdProvider.isRunning() && HttpdProvider.listeningPort() == p2
							&& HttpdProvider.port() == p2 && HttpdProvider.lastError() != null);
			check("the old listener still answers after a failed switch",
					body(p2, "/probe/").equals("probe /\n"));
		}
		check("after releasing the port the switch can be retried", HttpdProvider.setPort(p3)
				&& HttpdProvider.listeningPort() == p3 && body(p3, "/probe/").equals("probe /\n"));

		HttpdProvider.stop();
		try (ServerSocket occupied = new ServerSocket()) {
			occupied.bind(new InetSocketAddress(HttpdProvider.HOST, p4));
			check("a failed start while stopped stays stopped and reports the error",
					!HttpdProvider.start(p4) && !HttpdProvider.isRunning()
							&& HttpdProvider.port() == p4 && HttpdProvider.lastError() != null);
		}
		check("a failed bind is not sticky: another port can be started",
				HttpdProvider.setPort(p1) && HttpdProvider.start()
						&& HttpdProvider.isRunning() && body(p1, "/probe/").equals("probe /\n"));
		check("invalid ports are rejected without changing the active port",
				!HttpdProvider.setPort(0) && !HttpdProvider.setPort(70000)
						&& HttpdProvider.listeningPort() == p1);

		HttpdProvider.stop();

		// --httpd-port parsing: absent, both syntaxes, range checks, missing value, last wins
		LaunchOptions.PortArgument none = LaunchOptions.parsePort(new String[]{"--username", "Dev"});
		check("no flag means no automatic start", !none.present() && none.error() == null);
		LaunchOptions.PortArgument space = LaunchOptions.parsePort(
				new String[]{"--httpd-port", "4000", "--version", "26.3"});
		check("--httpd-port 4000 parses", space.present() && space.port() == 4000 && space.error() == null);
		LaunchOptions.PortArgument equals = LaunchOptions.parsePort(new String[]{"--httpd-port=4567"});
		check("--httpd-port=4567 parses", equals.present() && equals.port() == 4567 && equals.error() == null);
		LaunchOptions.PortArgument missing = LaunchOptions.parsePort(new String[]{"--httpd-port"});
		check("a flag without a value is present but invalid",
				missing.present() && missing.port() == -1 && missing.error() != null);
		LaunchOptions.PortArgument missingBeforeFlag = LaunchOptions.parsePort(
				new String[]{"--httpd-port", "--version", "26.3"});
		check("a following flag is not consumed as the value",
				missingBeforeFlag.present() && missingBeforeFlag.port() == -1
						&& missingBeforeFlag.error() != null);
		check("non-numeric and out-of-range values are invalid",
				invalid("--httpd-port=abc") && invalid("--httpd-port=0")
						&& invalid("--httpd-port=65536") && invalid("--httpd-port=-1"));
		LaunchOptions.PortArgument lastWins = LaunchOptions.parsePort(
				new String[]{"--httpd-port=4000", "--httpd-port", "5000"});
		check("the last --httpd-port occurrence wins",
				lastWins.present() && lastWins.port() == 5000 && lastWins.error() == null);

		System.out.println(failures == 0
				? "LIFECYCLE TESTS: all passed — manual start/stop, rebind rollback, retention of"
						+ " registrations and --httpd-port parsing"
				: "LIFECYCLE TESTS: " + failures + " FAILED");
		System.exit(failures == 0 ? 0 : 1);
	}

	private static boolean invalid(String arg) {
		LaunchOptions.PortArgument result = LaunchOptions.parsePort(new String[]{arg});
		return result.present() && result.port() == -1 && result.error() != null;
	}

	private static int freePort() throws IOException {
		try (ServerSocket socket = new ServerSocket()) {
			socket.bind(new InetSocketAddress(HttpdProvider.HOST, 0));
			return socket.getLocalPort();
		}
	}

	private static boolean reachable(int port) throws Exception {
		try (Socket socket = new Socket()) {
			socket.connect(new InetSocketAddress(HttpdProvider.HOST, port), 300);
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	private static String body(int port, String path) throws Exception {
		HttpResponse<String> response = CLIENT.send(HttpRequest.newBuilder(
				URI.create("http://" + HttpdProvider.HOST + ":" + port + path)).GET().build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (response.statusCode() != 200) {
			throw new IllegalStateException("HTTP " + response.statusCode() + " for " + path);
		}
		return response.body();
	}

	private static void check(String what, boolean ok) {
		if (ok) {
			System.out.println("ok   " + what);
		} else {
			failures++;
			System.out.println("FAIL " + what);
		}
	}

	private VerifyLifecycle() {
	}
}
