// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;

/** Client settings pages, independent of HTTP registration and listener state. */
public final class MineAgentSettings {
	private static final Logger LOG = LogManager.getLogger("httpd");
	private static final String HTTP_ID = "httpdprovider:http";
	private static final TreeMap<String, Entry> ENTRIES = new TreeMap<>();

	private MineAgentSettings() {}

	record Entry(String id, Component label, Function<Screen, Screen> factory) {}

	/**
	 * Register once during client initialization. The first registration for a modid:path wins.
	 * The factory runs on the client thread on each click; return a fresh screen that navigates
	 * back to the supplied parent. Invalid and duplicate entries are logged and ignored.
	 */
	public static synchronized void register(String id, Component label, Function<Screen, Screen> factory) {
		if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || label == null || factory == null) {
			LOG.warn("Ignoring invalid MineAgent settings entry: {}", id);
			return;
		}
		if (HTTP_ID.equals(id) || ENTRIES.containsKey(id)) {
			LOG.warn("Ignoring duplicate MineAgent settings entry: {}", id);
			return;
		}
		ENTRIES.put(id, new Entry(id, label.copy(), factory));
	}

	static synchronized List<Entry> snapshot() {
		int port = HttpdProvider.listeningPort();
		String status = port < 0 ? "未监听" : "127.0.0.1:" + port;
		List<Entry> entries = new ArrayList<>();
		entries.add(new Entry(HTTP_ID, Component.literal("HTTP 服务（" + status + "）"), HttpSettingsScreen::new));
		entries.addAll(ENTRIES.values());
		return List.copyOf(entries);
	}
}
