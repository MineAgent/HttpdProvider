// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd.mixin;

import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 26.2 replaces Online Options with this screen in singleplayer. Absent in 26.3. */
@Pseudo
@Mixin(targets = "net.minecraft.client.gui.screens.options.WorldOptionsScreen", remap = false)
public abstract class WorldOptionsScreenMixin extends Screen {
	protected WorldOptionsScreenMixin(Component title) {
		super(title);
	}

	// Fill the empty cell beside the fifth control (Restrictions) in the vanilla grid.
	@Redirect(method = "init", at = @At(value = "INVOKE", ordinal = 4,
			target = "Lnet/minecraft/client/gui/layouts/GridLayout$RowHelper;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
	private LayoutElement httpdprovider$addMineAgent(GridLayout.RowHelper row, LayoutElement restrictions) {
		LayoutElement result = row.addChild(restrictions);
		row.addChild(com.example.httpd.MineAgentScreen.entryButton(this));
		return result;
	}
}
