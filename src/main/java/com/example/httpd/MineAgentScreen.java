// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;

/** Shared home for the built-in HTTP settings and pages supplied by client mods. */
public final class MineAgentScreen extends Screen {
	private final Screen parent;
	private int page;
	private boolean failed;

	public static Button entryButton(Screen parent) {
		return Button.builder(Component.literal("MineAgent..."), button ->
				Minecraft.getInstance().setScreenAndShow(new MineAgentScreen(parent))).build();
	}

	public MineAgentScreen(Screen parent) {
		super(Component.literal("MineAgent"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		var entries = MineAgentSettings.snapshot();
		int rows = Math.max(1, (height - 106) / 24);
		int pages = (entries.size() + rows - 1) / rows;
		page = Math.min(page, pages - 1);
		int left = width / 2 - 100;
		String heading = pages == 1 ? "MineAgent" : "MineAgent   " + (page + 1) + " / " + pages;
		centerText(12, Component.literal(heading));
		if (failed) {
			centerText(29, Component.literal("无法打开设置页，请查看日志").withStyle(ChatFormatting.RED));
		}
		for (int i = 0; i < rows && page * rows + i < entries.size(); i++) {
			var entry = entries.get(page * rows + i);
			Component label = entry.label();
			boolean truncate = font.width(label) > 188;
			if (truncate) label = Component.literal(font.plainSubstrByWidth(label.getString(), 176) + "...");
			Button button = Button.builder(label, b -> open(entry)).bounds(left, 48 + i * 24, 200, 20).build();
			if (truncate) button.setTooltip(Tooltip.create(entry.label()));
			addRenderableWidget(button);
		}
		if (pages > 1) {
			addRenderableWidget(Button.builder(Component.literal("上一页"), b -> turn(-1))
					.bounds(left, height - 54, 98, 20).build()).active = page > 0;
			addRenderableWidget(Button.builder(Component.literal("下一页"), b -> turn(1))
					.bounds(left + 102, height - 54, 98, 20).build()).active = page + 1 < pages;
		}
		addRenderableWidget(Button.builder(Component.literal("返回"), b -> onClose())
				.bounds(left, height - 30, 200, 20).build());
	}

	private void centerText(int y, Component text) {
		int size = font.width(text);
		addRenderableWidget(new StringWidget((width - size) / 2, y, size, 18, text, font));
	}

	private void turn(int delta) {
		page += delta;
		failed = false;
		rebuildWidgets();
	}

	private void open(MineAgentSettings.Entry entry) {
		failed = false;
		try {
			Screen child = entry.factory().apply(this);
			if (child == null || child == this) throw new IllegalStateException("Expected a new settings screen");
			minecraft.setScreenAndShow(child);
		} catch (RuntimeException | LinkageError e) {
			LogManager.getLogger("httpd").error("Cannot open MineAgent settings: " + entry.id(), e);
			failed = true;
			minecraft.setScreenAndShow(this);
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}
}
