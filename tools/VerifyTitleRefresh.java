// SPDX-License-Identifier: LGPL-3.0-only
package com.example.httpd;

import java.net.ServerSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

/** Check title notifications without loading Minecraft. */
public final class VerifyTitleRefresh {
	public static void main(String[] args) throws Exception {
		List<Integer> ports = new ArrayList<>();
		HttpdProvider.setTitleRefresh(() -> ports.add(HttpdProvider.listeningPort()));
		InetAddress host = InetAddress.getByName(HttpdProvider.HOST);
		try {
			int first, second;
			try (ServerSocket reserved = new ServerSocket(0, 1, host)) {
				second = reserved.getLocalPort();
				try (ServerSocket tmp = new ServerSocket(0, 1, host)) {
					first = tmp.getLocalPort();
				}
				if (!HttpdProvider.start(first) || !HttpdProvider.start() || HttpdProvider.setPort(second)) {
					throw new AssertionError("start or occupied port check failed");
				}
			}
			if (!HttpdProvider.setPort(second)) throw new AssertionError("switch failed");
			HttpdProvider.stop();
			HttpdProvider.stop();
			if (!ports.equals(List.of(first, second, -1))) throw new AssertionError(ports);
			System.out.println("Title refresh notifications passed: " + ports);
		} finally {
			HttpdProvider.stop();
		}
	}
}
