package phelms.eiip.config;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import phelms.eiip.rules.Role;

/** How slot markers look. Global, not per profile (DESIGN.md 4.8). Colours are 0xRRGGBB. */
public record Display(
		boolean markers,
		boolean hud,
		boolean screens,
		boolean icon,
		boolean frame,
		boolean underline,
		boolean tint,
		int markerOpacity,
		int tintOpacity,
		Map<Marker, Integer> colors) {
	public static final int MIN_OPACITY = 10;
	public static final int MAX_OPACITY = 100;

	/** The kinds of slot that get a colour. A Free slot has none. */
	public enum Marker { PICK, FILTER, SOFT, HARD }

	public static final Display DEFAULT = new Display(true, true, true, true, false, true, false, 100, 35,
			Map.of(Marker.PICK, 0x55FF55, Marker.FILTER, 0x55AAFF, Marker.SOFT, 0xFFAA00, Marker.HARD, 0xFF5555));

	public Display {
		EnumMap<Marker, Integer> all = new EnumMap<>(colors);
		if (all.size() != Marker.values().length) {
			throw new IllegalArgumentException("every marker needs a colour");
		}
		colors = Collections.unmodifiableMap(all);
	}

	/** The colour of a slot with this role and filter, if it has one. A filter's colour wins. */
	public static Optional<Marker> markerOf(Role role, boolean hasFilter) {
		if (hasFilter) {
			return Optional.of(Marker.FILTER);
		}
		return switch (role) {
			case PICK -> Optional.of(Marker.PICK);
			case SOFT -> Optional.of(Marker.SOFT);
			case HARD -> Optional.of(Marker.HARD);
			case FREE -> Optional.empty();
		};
	}

	/** Reads {@code #RRGGBB}. */
	public static OptionalInt parseColor(String text) {
		return text.matches("#[0-9a-fA-F]{6}") ? OptionalInt.of(Integer.parseInt(text.substring(1), 16))
				: OptionalInt.empty();
	}

	public static String formatColor(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb);
	}

	/** All markers off or on, whatever the other settings say. They change only how things look. */
	public Display withMarkers(boolean value) {
		return new Display(value, hud, screens, icon, frame, underline, tint, markerOpacity, tintOpacity, colors);
	}

	public Display withHud(boolean value) {
		return new Display(markers, value, screens, icon, frame, underline, tint, markerOpacity, tintOpacity, colors);
	}

	public Display withScreens(boolean value) {
		return new Display(markers, hud, value, icon, frame, underline, tint, markerOpacity, tintOpacity, colors);
	}

	public Display withIcon(boolean value) {
		return new Display(markers, hud, screens, value, frame, underline, tint, markerOpacity, tintOpacity, colors);
	}

	public Display withFrame(boolean value) {
		return new Display(markers, hud, screens, icon, value, underline, tint, markerOpacity, tintOpacity, colors);
	}

	public Display withUnderline(boolean value) {
		return new Display(markers, hud, screens, icon, frame, value, tint, markerOpacity, tintOpacity, colors);
	}

	public Display withTint(boolean value) {
		return new Display(markers, hud, screens, icon, frame, underline, value, markerOpacity, tintOpacity, colors);
	}

	public Display withMarkerOpacity(int value) {
		return new Display(markers, hud, screens, icon, frame, underline, tint, value, tintOpacity, colors);
	}

	public Display withTintOpacity(int value) {
		return new Display(markers, hud, screens, icon, frame, underline, tint, markerOpacity, value, colors);
	}

	public Display withColor(Marker marker, int rgb) {
		Map<Marker, Integer> changed = new EnumMap<>(colors);
		changed.put(marker, rgb);
		return new Display(markers, hud, screens, icon, frame, underline, tint, markerOpacity, tintOpacity, changed);
	}
}
