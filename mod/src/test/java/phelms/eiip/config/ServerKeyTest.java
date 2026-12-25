package phelms.eiip.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ServerKeyTest {
	@ParameterizedTest
	@CsvSource({
			"play.example.net, play.example.net",
			"' Play.Example.NET ', play.example.net",
			"play.example.net., play.example.net",
			"play.example.net:25565, play.example.net",
			"play.example.net.:25565, play.example.net",
			"play.example.net:25566, play.example.net:25566",
			"play.example.net.:25566, play.example.net:25566",
			"play.example.net:, play.example.net",
			"192.0.2.7:25565, 192.0.2.7",
			"[2001:DB8::1]:25565, [2001:db8::1]",
			"[2001:db8::1]:19132, [2001:db8::1]:19132",
			"[2001:db8::1], [2001:db8::1]",
			"2001:db8::25565, 2001:db8::25565",
			"'', ''", ":25565, ''"})
	void ordinaryServers(String address, String expected) {
		assertEquals(expected, ServerKey.of(address));
	}

	@ParameterizedTest
	@CsvSource({"192.0.2.7:54321, lan:192.0.2.7", "192.0.2.7, lan:192.0.2.7", "[fe80::1]:54321, lan:[fe80::1]",
			"[fe80::1], lan:[fe80::1]"})
	void lanWorldsIgnoreThePort(String address, String expected) {
		assertEquals(expected, ServerKey.lan(address));
	}

	@Test
	void theOtherKinds() {
		assertEquals("singleplayer", ServerKey.SINGLEPLAYER);
		assertEquals("realms:My Realm", ServerKey.realms(" My Realm "));
	}
}
