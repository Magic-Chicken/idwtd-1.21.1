package com.magic_chicken.idwtd;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

public class IDWTD implements ModInitializer {
	public static final String MOD_ID = "idwtd";
	public static final Path CONFIG_PATH = Paths.get("config", MOD_ID + ".properties");

	public static boolean enabled = true;
	public static float healthThreshold = 5.0f;
	public static int disconnectDelay = 1;

	private static KeyBinding toggleKey;
	private static KeyBinding configKey;

	private static long lastWarningTime = 0;
	private static boolean shouldDisconnect = false;

	@Override
	public void onInitialize() {
		loadConfig();

		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.idwtd.toggle",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_H,
				"category.idwtd"
		));

		configKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.idwtd.config",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_J,
				"category.idwtd"
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (toggleKey.wasPressed()) {
				enabled = !enabled;
				if (client.player != null) {
					String status = enabled ? "§aEnabled" : "§cDisabled";
					client.player.sendMessage(Text.literal("§6[IDWTD] §fAuto Leave" + status));
				}
				saveConfig();
			}

			if (configKey.wasPressed() && client.currentScreen == null) {
				client.setScreen(new ConfigScreen(null));
			}

			handleHealthCheck(client);
		});

		HudRenderCallback.EVENT.register((context, tickDelta) -> {
			if (MinecraftClient.getInstance().currentScreen == null) {
				renderStatusOverlay(context);
			}
		});
	}

	private void handleHealthCheck(MinecraftClient client) {
		if (!enabled || client.world == null || client.player == null) return;

		float currentHealth = client.player.getHealth();

		if (currentHealth <= healthThreshold) {
			if (lastWarningTime == 0) {
				client.player.sendMessage(Text.literal("§6[IDWTD] §cLow Health! §eLeave in" + disconnectDelay + "second(s)"));
				lastWarningTime = System.currentTimeMillis();
			}

			shouldDisconnect = true;

			if (System.currentTimeMillis() - lastWarningTime > disconnectDelay * 1000L) {
				shouldDisconnect = false;
				lastWarningTime = 0;

				if (client.getNetworkHandler() != null) {
					client.getNetworkHandler().getConnection().disconnect(Text.literal("§cLeaved"));
				}
			}
		} else {
			shouldDisconnect = false;
			lastWarningTime = 0;
		}
	}

	private void renderStatusOverlay(DrawContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null || client.player == null) return;

		int width = client.getWindow().getScaledWidth();
		int height = client.getWindow().getScaledHeight();

		String status = "§6[IDWTD] §fAuto Leave " + (enabled ? "§aenabled" : "§cdisabled");
		context.drawTextWithShadow(client.textRenderer, status, width - client.textRenderer.getWidth(status) - 10, 10, 0xFFFFFF);

		if (enabled) {
			String thresholdText = "§6Leave Health §f" + String.format("%.1f", healthThreshold);
			context.drawTextWithShadow(client.textRenderer, thresholdText, width - client.textRenderer.getWidth(thresholdText) - 10, 25, 0xFFFFFF);

			float currentHealth = client.player.getHealth();
			String healthColor = currentHealth <= healthThreshold ? "§c" : "§a";
			String healthText = "§6Now " + healthColor + String.format("%.1f", currentHealth);
			context.drawTextWithShadow(client.textRenderer, healthText, width - client.textRenderer.getWidth(healthText) - 10, 40, 0xFFFFFF);

			if (shouldDisconnect) {
				int secondsLeft = disconnectDelay - (int)((System.currentTimeMillis() - lastWarningTime) / 1000);
				if (secondsLeft > 0) {
					String countdown = "§cLeaving in §f" + secondsLeft + "s";
					context.drawTextWithShadow(client.textRenderer, countdown, width - client.textRenderer.getWidth(countdown) - 10, 55, 0xFFFFFF);
				}
			}
		}
	}

	public static void loadConfig() {
		if (!Files.exists(CONFIG_PATH)) {
			saveConfig();
			return;
		}

		Properties props = new Properties();
		try {
			props.load(Files.newInputStream(CONFIG_PATH));
			enabled = Boolean.parseBoolean(props.getProperty("enabled", "true"));
			healthThreshold = Float.parseFloat(props.getProperty("healthThreshold", "5.0"));
			disconnectDelay = Integer.parseInt(props.getProperty("disconnectDelay", "3"));
		} catch (IOException e) {
			System.err.println("Failed to load IDWTD config: " + e.getMessage());
		}
	}

	public static void saveConfig() {
		Properties props = new Properties();
		props.setProperty("enabled", String.valueOf(enabled));
		props.setProperty("healthThreshold", String.valueOf(healthThreshold));
		props.setProperty("disconnectDelay", String.valueOf(disconnectDelay));

		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			props.store(Files.newOutputStream(CONFIG_PATH), "IDWTD Configuration");
		} catch (IOException e) {
			System.err.println("Failed to save IDWTD config: " + e.getMessage());
		}
	}

	public static class ConfigScreen extends Screen {
		private final Screen parent;

		protected ConfigScreen(Screen parent) {
			super(Text.literal("IDWTD Settings"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			super.init();

			TextWidget title = new TextWidget(
					Text.literal("§6§lIDWTD Settings"),
					textRenderer
			);
			title.setPosition(width / 2 - title.getWidth() / 2, 20);
			addDrawableChild(title);

			ButtonWidget toggleButton = ButtonWidget.builder(
					Text.literal(enabled ? "§aenabled" : "§cdisabled"),
					button -> {
						enabled = !enabled;
						button.setMessage(Text.literal(enabled ? "§aenabled" : "§cdisabled"));
						saveConfig();
					}
			).dimensions(width / 2 - 100, 60, 200, 20).build();
			addDrawableChild(toggleButton);

			// 血量阈值滑块
			addDrawableChild(new SliderWidget(width / 2 - 100, 90, 200, 20,
					Text.literal("Leave Health " + String.format("%.1f", healthThreshold)),
					healthThreshold / 20.0f) {

				@Override
				protected void updateMessage() {
					this.setMessage(Text.literal("Leave Health" + String.format("%.1f", healthThreshold)));
				}

				@Override
				protected void applyValue() {
					healthThreshold = (float) (this.value * 20);
					saveConfig();
				}
			});

			// 断开延迟滑块
			addDrawableChild(new SliderWidget(width / 2 - 100, 120, 200, 20,
					Text.literal("Leave delay" + disconnectDelay + "s"),
					disconnectDelay / 10.0f) {

				@Override
				protected void updateMessage() {
					this.setMessage(Text.literal("Leave delay" + disconnectDelay + "s"));
				}

				@Override
				protected void applyValue() {
					disconnectDelay = (int) (this.value * 10);
					saveConfig();
				}
			});

			ButtonWidget backButton = ButtonWidget.builder(
					Text.literal("return"),
					button -> client.setScreen(parent)
			).dimensions(width / 2 - 100, 160, 200, 20).build();
			addDrawableChild(backButton);
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			renderBackground(context);
			super.render(context, mouseX, mouseY, delta);

			context.drawCenteredTextWithShadow(textRenderer, Text.literal("§7Leave when low health"),
					width / 2, 40, 0xFFFFFF);

			context.drawCenteredTextWithShadow(textRenderer, Text.literal("§7Keybinds: H - Enable/Disable | J - Open Setting GUI"),
					width / 2, height - 30, 0xAAAAAA);
		}

		private void renderBackground(DrawContext context) {
		}
	}
}