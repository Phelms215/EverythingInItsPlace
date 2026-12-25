package phelms.eiip.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import phelms.eiip.config.Display.Marker;
import phelms.eiip.rules.Role;

class DisplayTest {
	@Test
	void everyRoleButFreeHasAColour() {
		assertEquals(Optional.of(Marker.PICK), Display.markerOf(Role.PICK, false));
		assertEquals(Optional.of(Marker.SOFT), Display.markerOf(Role.SOFT, false));
		assertEquals(Optional.of(Marker.HARD), Display.markerOf(Role.HARD, false));
		assertEquals(Optional.empty(), Display.markerOf(Role.FREE, false));
	}

	@Test
	void aFiltersColourWins() {
		for (Role role : Role.values()) {
			assertEquals(Optional.of(Marker.FILTER), Display.markerOf(role, true));
		}
	}

	@Test
	void colours() {
		assertEquals(OptionalInt.of(0x00AAFF), Display.parseColor("#00aaFF"));
		assertEquals("#00AAFF", Display.formatColor(0x00AAFF));
		assertTrue(Display.parseColor("#00AAF").isEmpty());
		assertTrue(Display.parseColor("00AAFFF").isEmpty());
	}
}
