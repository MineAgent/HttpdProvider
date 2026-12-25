// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Client entrypoint: arms the exit watcher and starts listening at startup only when
 * {@code --httpd-port} was passed on the launch command line.
 *
 * <p>Without that argument the server stays stopped; the player starts it from Options > Online
 * Options > MineAgent. The port is chosen for that run only and is never persisted. Mods may
 * register before or after this entrypoint runs.</p>
 */
public class HttpdProviderMod implements ClientModInitializer {
	private static final Logger LOG = LogManager.getLogger("httpd");

	@Override
	public void onInitializeClient() {
		// HttpServer's "HTTP-Dispatcher" thread is not a daemon, and the JVM only exits once every
		// non-daemon thread has finished. Stopping the server when the render thread is gone removes
		// that thread, so a normal quit really is a normal quit - no 15 s wait, no post-main watchdog
		// crash report about this mod.
		//
		// Nothing beyond that: the JVM is *not* ended here. Other mods leave non-daemon threads
		// behind too (Baritone keeps a worker pool), and a watchdog report about those is a true
		// positive that names them in its thread dump, so it is left in place.
		//
		// It is installed *before* the server is started, and whether or not the server can start at
		// all: the realistic case where binding fails is a second game instance, and the teardown has
		// to be harmless then. HttpdProvider::stop is idempotent, so it is.
		ClientExitWatcher.onClientExit(HttpdProvider::stop);
		// Also tear down on a real JVM shutdown (crash, SIGTERM, System.exit elsewhere, ...).
		Runtime.getRuntime().addShutdownHook(new Thread(HttpdProvider::stop, "httpd-shutdown"));

		// Listening is always an explicit action, either from the MineAgent screen or from the
		// --httpd-port launch argument below. No port is loaded from disk.
		HttpdProvider.setTitleRefresh(WindowTitle::refresh);
		LaunchOptions.PortArgument requested = LaunchOptions.parsePort(
				FabricLoader.getInstance().getLaunchArguments(false));
		if (!requested.present()) {
			LOG.info("MGHttpdProvider is not listening at startup; use Options > MineAgent or "
					+ LaunchOptions.PORT_FLAG + "=<port>");
			return;
		}
		if (requested.error() != null) {
			LOG.warn("ignoring launch argument: " + requested.error());
			return;
		}
		HttpdProvider.start(requested.port());
	}
}
