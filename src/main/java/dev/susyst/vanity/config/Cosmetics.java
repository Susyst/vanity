package dev.susyst.vanity.config;

/** The 3D cosmetics you wear: a hat, something on your face, something on your back, and a pet. */
public final class Cosmetics {
	/** What's worn in one spot, and how. */
	public static final class Piece {
		/** Null for nothing. */
		public Accessory item;
		/** RGB color, or -1 for the cosmetic's own. */
		public int color = -1;
		public float size = 1.0F;
		/** Moved up and forward, in pixels of the player model. */
		public float height;
		public float forward;

		/** The color it's drawn in. */
		public int shownColor() {
			return this.color >= 0 ? this.color : this.item == null ? 0xFFFFFF : this.item.color;
		}

		public void resetStyle() {
			this.color = -1;
			this.size = 1.0F;
			this.height = 0.0F;
			this.forward = 0.0F;
		}

		Piece copy() {
			Piece copy = new Piece();
			copy.item = this.item;
			copy.color = this.color;
			copy.size = this.size;
			copy.height = this.height;
			copy.forward = this.forward;
			return copy;
		}

		void sanitize(Accessory.Spot spot) {
			if (this.item != null && this.item.spot != spot) this.item = null;
			if (this.color < 0) this.color = -1;
			else this.color &= 0xFFFFFF;
			this.size = clamp(this.size, 0.5F, 2.0F, 1.0F);
			this.height = clamp(this.height, -8.0F, 8.0F, 0.0F);
			this.forward = clamp(this.forward, -8.0F, 8.0F, 0.0F);
		}
	}

	public Piece hat = new Piece();
	public Piece face = new Piece();
	public Piece back = new Piece();
	public Piece pet = new Piece();

	public Piece get(Accessory.Spot spot) {
		return switch (spot) {
			case HAT -> this.hat;
			case FACE -> this.face;
			case BACK -> this.back;
			case PET -> this.pet;
		};
	}

	public Cosmetics copy() {
		Cosmetics copy = new Cosmetics();
		copy.hat = this.hat.copy();
		copy.face = this.face.copy();
		copy.back = this.back.copy();
		copy.pet = this.pet.copy();
		return copy;
	}

	void sanitize() {
		if (this.hat == null) this.hat = new Piece();
		if (this.face == null) this.face = new Piece();
		if (this.back == null) this.back = new Piece();
		if (this.pet == null) this.pet = new Piece();
		for (Accessory.Spot spot : Accessory.Spot.values()) this.get(spot).sanitize(spot);
	}

	static float clamp(float value, float min, float max, float fallback) {
		return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
	}
}
