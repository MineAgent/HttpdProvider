// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd;

/**
 * Reads the provider's own game launch argument without depending on Minecraft or the loader.
 *
 * <p>{@code --httpd-port 4000} and {@code --httpd-port=4000} are both accepted. The argument only
 * applies to the current launch; it is never written to the saved configuration.</p>
 */
public final class LaunchOptions {
	public static final String PORT_FLAG = "--httpd-port";
	private static final int MIN_PORT = 1;
	private static final int MAX_PORT = 65535;

	/**
	 * Result of scanning the launch arguments. {@code present} is true when the flag occurred at
	 * all; {@code error} is non-null when it was present but unusable, in which case {@code port}
	 * is {@code -1}.
	 */
	public record PortArgument(boolean present, int port, String error) {
		public static PortArgument absent() {
			return new PortArgument(false, -1, null);
		}
	}

	private LaunchOptions() {
	}

	/**
	 * Finds the last {@code --httpd-port} argument and validates its value. Never touches or
	 * reports other launch arguments, which may contain sensitive values.
	 */
	public static PortArgument parsePort(String[] args) {
		if (args == null) {
			return PortArgument.absent();
		}
		boolean present = false;
		String value = null;
		for (int i = 0; i < args.length; i++) {
			String arg = args[i];
			if (arg == null) {
				continue;
			}
			if (arg.equals(PORT_FLAG)) {
				present = true;
				if (i + 1 >= args.length || args[i + 1] == null || args[i + 1].startsWith("--")) {
					value = null;
				} else {
					value = args[++i];
				}
			} else if (arg.startsWith(PORT_FLAG + "=")) {
				present = true;
				value = arg.substring(PORT_FLAG.length() + 1);
			}
		}
		if (!present) {
			return PortArgument.absent();
		}
		if (value == null || value.isBlank()) {
			return new PortArgument(true, -1, PORT_FLAG + " 缺少数值，例如 " + PORT_FLAG + "=4000");
		}
		try {
			int port = Integer.parseInt(value.trim());
			if (port < MIN_PORT || port > MAX_PORT) {
				return new PortArgument(true, -1,
						PORT_FLAG + " 的端口必须在 " + MIN_PORT + " 到 " + MAX_PORT + " 之间: " + value);
			}
			return new PortArgument(true, port, null);
		} catch (NumberFormatException e) {
			return new PortArgument(true, -1,
					PORT_FLAG + " 的端口必须是整数: " + value);
		}
	}
}
