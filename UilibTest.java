package dev.susyst.vanity.test;

import java.lang.reflect.Method;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.Screen;

/** Opens every page of UI Lib's own test screen, on the menu and then resized, so all widgets and mixins run. */
public final class UilibTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			this.pages(context);
		}
	}

	private void pages(ClientGameTestContext context) {
		context.setScreen(() -> {
			try {
				return (Screen) Class.forName("com.daqem.uilib.test.client.gui.TestScreen").getConstructor().newInstance();
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});

		for (int page = 0; page < 6; page++) {
			context.waitTicks(10);
			context.takeScreenshot("uilib_page_" + page);
			context.runOnClient(client -> {
				try {
					Screen screen = client.gui.screen();
					Method next = screen.getClass().getDeclaredMethod("nextComponent");
					next.setAccessible(true);
					next.invoke(screen);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			});
		}

		context.setScreen(() -> null);
		context.waitTicks(5);
	}
}
