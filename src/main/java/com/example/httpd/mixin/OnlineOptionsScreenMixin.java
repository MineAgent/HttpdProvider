// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.httpd.mixin;

import com.example.httpd.MineAgentScreen;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the MineAgent button at the end of the Online Options list. */
@Mixin(OptionsSubScreen.class)
public abstract class OnlineOptionsScreenMixin extends Screen {
	@Shadow
	protected OptionsList list;

	protected OnlineOptionsScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "addContents", at = @At("TAIL"))
	private void httpdprovider$addMineAgentButton(CallbackInfo ci) {
		if ((Object) this instanceof OnlineOptionsScreen) {
			list.addBig(MineAgentScreen.entryButton(this));
		}
	}
}
