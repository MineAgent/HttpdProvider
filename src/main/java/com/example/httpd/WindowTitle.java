// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Appends the current HTTP port to the game window title while the provider is listening, so a
 * client is recognizable as the one serving on that port.
 *
 * <p>There is deliberately no platform specific code: the title is written through
 * {@link Window#setTitle(String)} (see {@code WindowTitleMixin}), which is the single place every
 * title change goes through, including Minecraft's own {@code updateTitle()} after joining or
 * leaving a world. The native backend is GLFW in 26.2 and SDL in 26.3, so the native title is never
 * read and the mixin stays backend neutral. The suffix is applied once at startup by
 * {@link #refresh()} so the very first title -
 * the one the window is created with - carries it as well.</p>
 *
 * <p>When the server is not listening (the default at startup, after Stop, or after a failed
 * bind), {@link HttpdProvider#isRunning()} is false and the title is left completely alone. The
 * title is refreshed immediately whenever listening starts, stops, or switches port.</p>
 */
public final class WindowTitle {
	private static final Logger LOG = LogManager.getLogger("httpd");

	private WindowTitle() {
	}

	/**
	 * Decorates a window title: while the HTTP server is listening, its active port is appended
	 * unless the title already ends with it (so repeated updates never stack up suffixes).
	 *
	 * @param title the title Minecraft computed, may be null
	 * @return the title to put on the window
	 */
	public static String decorate(String title) {
		int port = HttpdProvider.listeningPort();
		if (title == null || port < 0) {
			return title;
		}
		String suffix = " - " + port;
		if (title.endsWith(suffix)) {
			return title;
		}
		return title + suffix;
	}

	/**
	 * Re-applies the current title once, right after the server came up. The window carries a title
	 * that was computed before the mods' entrypoints ran, so without this the suffix would only show
	 * up at the first later title update (joining or leaving a world).
	 *
	 * <p>The client entrypoints run inside {@code Minecraft}'s constructor, before the window is
	 * created, so this cannot touch the title directly: {@link Minecraft#execute} queues it for the
	 * render thread, where it runs on the first tick with the window up. Window title changes have
	 * to happen on that thread regardless of the window backend.</p>
	 */
	public static void refresh() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			LOG.info("client not constructed yet, the port suffix is applied on the next title update");
			return;
		}
		minecraft.execute(WindowTitle::apply);
	}

	/** Runs on the render thread: re-applies the title so the port suffix shows up right away. */
	private static void apply() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			return;
		}
		Window window = minecraft.getWindow();
		if (window == null) {
			LOG.info("window not created yet, the port suffix is applied on the next title update");
			return;
		}

		try {
			minecraft.updateTitle();
			int port = HttpdProvider.listeningPort();
			LOG.info(port < 0
					? "window title no longer carries a HTTP port suffix"
					: "window title now carries the \" - " + port + "\" suffix");
		} catch (Throwable t) {
			// A cosmetic extra must never keep the game from starting.
			LOG.warn("could not append the port to the window title", t);
		}
	}
}
