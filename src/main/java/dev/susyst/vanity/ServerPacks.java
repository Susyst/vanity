package dev.susyst.vanity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.server.packs.repository.Pack;

/**
 * Lets you move resource packs a server sends (like Wynncraft's) in the Resource Packs screen, so a GUI pack of yours
 * can sit above them. Vanilla pins server packs to the top. Vanity remembers which of your packs you put above the
 * server's, and keeps them there every time you join, even though the server pack's id changes each session.
 */
public final class ServerPacks {
	/** A server pack was moved since packs were last applied. */
	private static boolean moved;

	private ServerPacks() {
	}

	/** Whether a server pack was moved since the last call, so packs need a reload. */
	public static boolean takeMoved() {
		boolean was = moved;
		moved = false;
		return was;
	}

	public static boolean isServerPack(String id) {
		return id.startsWith("server/");
	}

	static boolean enabled() {
		return VanityClient.config().movableServerPacks;
	}

	/** Server packs can be moved like any other pack. */
	public static boolean movable(Pack pack) {
		return enabled() && isServerPack(pack.getId());
	}

	/**
	 * The selected packs are being set in this order (bottom first), e.g. from the Resource Packs screen: if it has
	 * server packs, remember your packs that sit above them.
	 */
	public static void remember(Collection<String> ids) {
		if (!enabled()) return;
		List<String> above = new ArrayList<>();
		boolean seenServer = false;

		for (String id : ids) {
			if (isServerPack(id)) {
				seenServer = true;
			} else if (seenServer) {
				above.add(id);
			}
		}

		if (!seenServer) return;
		if (!above.equals(VanityClient.config().packsAboveServer)) {
			moved = true;
			VanityClient.config().packsAboveServer = above;
			VanityClient.config().save();
		}
	}

	/** Puts the server packs right under the first of your packs you keep above them (bottom first order). */
	public static List<Pack> reorder(List<Pack> packs) {
		if (!enabled()) return packs;
		List<String> above = VanityClient.config().packsAboveServer;
		if (above.isEmpty()) return packs;

		List<Pack> server = new ArrayList<>();
		List<Pack> rest = new ArrayList<>();
		for (Pack pack : packs) (isServerPack(pack.getId()) ? server : rest).add(pack);
		if (server.isEmpty()) return packs;

		int insert = rest.size();
		for (int i = 0; i < rest.size(); i++) {
			if (above.contains(rest.get(i).getId())) {
				insert = i;
				break;
			}
		}

		List<Pack> result = new ArrayList<>(rest.subList(0, insert));
		result.addAll(server);
		result.addAll(rest.subList(insert, rest.size()));
		return List.copyOf(result);
	}
}
