/* ==================================================================
 * ExpectedPowerTests.java - 15 Dec 2026 6:56:49 am
 *
 * Copyright 2026 SolarNetwork.net Dev Team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ==================================================================
 */

package s10k.node.sim.filter.sim.test;

import static org.assertj.core.api.BDDAssertions.from;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.list;
import static org.assertj.core.groups.Tuple.tuple;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import s10k.node.sim.filter.domain.CommandInfo;
import s10k.node.sim.filter.domain.FilterConfig;
import s10k.node.sim.filter.domain.FilterStep;
import s10k.node.sim.filter.domain.FilterStep.Status;
import s10k.node.sim.filter.domain.SimConfig;
import s10k.node.sim.filter.domain.SimulationEnvironment;
import s10k.node.sim.filter.domain.SimulationMessage;
import s10k.node.sim.filter.domain.SimulationOptions;
import s10k.node.sim.filter.domain.SimulationRequest;
import s10k.node.sim.filter.domain.SimulationResult;
import s10k.node.sim.filter.registry.FilterTypeRegistry;
import s10k.node.sim.filter.registry.StandardFilterTypes;
import s10k.node.sim.filter.sim.SimulationEngine;
import net.solarnetwork.common.expr.spel.SpelExpressionService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Test cases for simulating the PV Expected Power Calculator (pvlib) filter,
 * with a stand-in script for its command, and a stand-in pvlib server.
 *
 * <p>
 * The settings blank the Server URL, so the filter runs its command, as on a
 * node, unless a test gives it a server.
 * </p>
 *
 * @author matt
 * @version 1.0
 */
public class ExpectedPowerTests {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final String SPEL = SpelExpressionService.class.getName();

	private static final String WEATHER_DATUM = """
			{"created":"2026-06-01 02:00:00Z","sourceId":"/weather/1",
			"i":{"irradiance":600,"irradiance_rear":80,"temp":17,"wspeed":2}}""";

	@TempDir
	private Path tmp;

	private SimulationEngine engine;

	@BeforeEach
	public void setup() {
		engine = new SimulationEngine(new FilterTypeRegistry(StandardFilterTypes.definitions()),
				new SpelExpressionService());
	}

	/**
	 * Copy a stand-in command script out of the test resources, so it can run.
	 */
	private String script(String name) throws IOException {
		final Path dest = tmp.resolve(name);
		try (InputStream in = getClass().getResourceAsStream(name)) {
			Files.copy(in, dest);
		}
		dest.toFile().setExecutable(true);
		return dest.toString();
	}

	/**
	 * Settings with the command, a location and an orientation, and more
	 * settings.
	 */
	private static Map<String, String> located(String command, String... more) {
		Map<String, String> s = new LinkedHashMap<>();
		s.put("uid", "PV");
		s.put("command", command);
		s.put("serverUrl", "");
		s.put("timeZoneId", "UTC");
		s.put("lat", "-36.8");
		s.put("lon", "174.7");
		s.put("tilt", "30");
		s.put("azimuth", "0");
		for ( int i = 0; i < more.length; i += 2 ) {
			s.put(more[i], more[i + 1]);
		}
		return s;
	}

	private static SimulationRequest request(Map<String, String> settings, String datumJson,
			SimulationEnvironment env, String... allowedCommands) {
		final JsonNode datum = JSON.readTree(datumJson);
		final List<FilterConfig> filters = List.of(
				new FilterConfig("main", StandardFilterTypes.CHAIN, null, Map.of("uid", "Main"),
						List.of("pv")),
				new FilterConfig("pv", StandardFilterTypes.PVLIB_EXPECTED_POWER, null, settings, null));
		return new SimulationRequest(new SimConfig(filters, "main"), null, List.of(datum), null, env,
				new SimulationOptions(null, null, null, null, null, null, null,
						List.of(allowedCommands)));
	}

	private static FilterStep pvStep(SimulationResult result) {
		return result.datum().getFirst().steps().get(1);
	}

	@Test
	public void allowedCommand() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");
		final Map<String, String> settings = located(cmd, "pdc0", "6000", "gammaPdc", "-0.0035",
				"rackingName", "close_mount_glass_glass", "bifacial", "true", "poaBackPropertyName",
				"irradiance_rear", "inverterEfficiency", "0.97", "inverterEfficiencyCurveValue",
				"10=96.2, 50=98.1, 100=97.8", "lossPercent", "9.61", "lossLowLightPercent", "3",
				"lossWiringPercent", "2", "expressionConfigsCount", "2", "expressionConfigs[0].name",
				"limit", "expressionConfigs[0].datumPropertyTypeKey", "i",
				"expressionConfigs[0].expressionServiceId", SPEL, "expressionConfigs[0].expression",
				"clipping ? 0 : pac0", "expressionConfigs[1].name", "dc",
				"expressionConfigs[1].datumPropertyTypeKey", "i",
				"expressionConfigs[1].expressionServiceId", SPEL, "expressionConfigs[1].expression",
				"p_dc");

		// WHEN
		SimulationResult result = engine.simulate(request(settings, WEATHER_DATUM, null, cmd));

		// THEN
		final FilterStep step = pvStep(result);
		// @formatter:off
		then(result.messages())
			.as("No problems, as a blank Server URL runs the command on a node too")
			.isEmpty()
			;
		then(step)
			.as("The filter changed the datum")
			.returns(Status.Changed, from(FilterStep::status))
			;
		then(step.output().i())
			.as("Expected power from the command result")
			.containsEntry("watts_expected", new BigDecimal("4321.5"))
			.as("Expressions of the command result")
			.containsEntry("limit", 5000)
			.containsEntry("dc", new BigDecimal("4500.25"))
			;
		then(step.commands())
			.as("The command ran")
			.singleElement()
			.returns(true, from(CommandInfo::ran))
			.satisfies(c -> {
				then(c.command())
					.as("Command path first")
					.startsWith(cmd)
					.as("Readings from the datum")
					.containsSubsequence("--irradiance", "600")
					.containsSubsequence("--poa-back", "80")
					.containsSubsequence("--temp-air", "17")
					.containsSubsequence("--wind-speed", "2")
					.containsSubsequence("--date", "2026-06-01T02:00Z")
					.as("Modules and inverter from the settings")
					.containsSubsequence("--pdc0", "6000")
					.containsSubsequence("--gamma-pdc", "-0.0035")
					.containsSubsequence("--racking", "close_mount_glass_glass")
					.containsSubsequence("--bifacial", "true")
					.containsSubsequence("--inverter-efficiency-curve", "10=96.2,50=98.1,100=97.8")
					.containsSubsequence("--loss-percent", "9.61")
					.containsSubsequence("--loss-low-light-percent", "3")
					.containsSubsequence("--loss-wiring-percent", "2")
					.as("The curve replaces the inverter efficiency")
					.doesNotContain("--inverter-efficiency")
					;
				then(c.result())
					.as("Command result")
					.containsEntry("p_ac", new BigDecimal("4321.5"))
					;
			})
			;
		// @formatter:on
	}

	@Test
	public void poaReadingAndPowerResultKey() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");
		final Map<String, String> settings = located(cmd, "pdc0", "6000", "ghiPropertyName", "",
				"poaPropertyName", "irradiance_poa", "poaSensorTilt", "10", "powerPropertyName",
				"watts_dc", "powerResultKey", "p_dc");

		// WHEN
		SimulationResult result = engine.simulate(request(settings, """
				{"created":"2026-06-01 02:00:00Z","sourceId":"/weather/1",
				"i":{"irradiance":600,"irradiance_poa":650}}""", null, cmd));

		// THEN
		final FilterStep step = pvStep(result);
		// @formatter:off
		then(step.output().i())
			.as("The result key into the power property")
			.containsEntry("watts_dc", new BigDecimal("4500.25"))
			.doesNotContainKey("watts_expected")
			;
		then(step.commands())
			.as("The command ran")
			.singleElement()
			.extracting(CommandInfo::command, list(String.class))
			.as("Only the POA reading, from a sensor at its own tilt")
			.containsSubsequence("--poa", "650")
			.containsSubsequence("--poa-sensor-tilt", "10")
			.doesNotContain("--irradiance")
			;
		// @formatter:on
	}

	@Test
	public void datumMetadata() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");
		final SimulationEnvironment env = new SimulationEnvironment(null, null, null, null, null,
				Map.of("/weather/1", JSON.readTree("""
						{"pm":{"pv":{"lat":-43.5,"lon":172.6,"pdc0":5000,"inverterEfficiency":0.97,
						"inverterEfficiencyCurve":{"10":96,"50":98,"100":97.5}}}}""")), null, null);
		final Map<String, String> settings = new LinkedHashMap<>();
		settings.put("uid", "PV");
		settings.put("command", cmd);
		settings.put("serverUrl", "");
		settings.put("metadataPath", "/pm/pv");

		// WHEN
		SimulationResult result = engine.simulate(request(settings, WEATHER_DATUM, env, cmd));

		// THEN
		// @formatter:off
		then(pvStep(result).commands())
			.as("The command ran")
			.singleElement()
			.extracting(CommandInfo::command, list(String.class))
			.as("Options from the datum metadata")
			.containsSubsequence("--latitude", "-43.5")
			.containsSubsequence("--pdc0", "5000")
			.as("The curve from metadata replaces the inverter efficiency")
			.containsSubsequence("--inverter-efficiency-curve", "10=96,50=98,100=97.5")
			.doesNotContain("--inverter-efficiency")
			;
		then(result.messages())
			.as("No messages")
			.isEmpty()
			;
		// @formatter:on
	}

	@Test
	public void noDcRating() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");

		// WHEN
		SimulationResult result = engine.simulate(request(located(cmd), WEATHER_DATUM, null, cmd));

		// THEN
		// @formatter:off
		then(pvStep(result))
			.as("The datum is unchanged")
			.returns(Status.Unchanged, from(FilterStep::status))
			.as("Without a DC rating, the command does not run")
			.returns(List.of(), from(FilterStep::commands))
			;
		then(result.messages())
			.as("The filter's warning is reported")
			.extracting(SimulationMessage::code, SimulationMessage::filterId)
			.containsExactly(tuple(SimulationMessage.CODE_FILTER_LOG, "pv"))
			;
		then(result.messages().getFirst().message())
			.as("Warning text")
			.contains("No DC rating available")
			;
		// @formatter:on
	}

	@Test
	public void noReadings() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");

		// WHEN
		SimulationResult result = engine.simulate(request(located(cmd, "pdc0", "6000"), """
				{"created":"2026-06-01 02:00:00Z","sourceId":"/meter/1","i":{"watts":1200}}""", null,
				cmd));

		// THEN
		// @formatter:off
		then(pvStep(result))
			.as("A datum without an irradiance reading is skipped")
			.returns(Status.Skipped, from(FilterStep::status))
			.returns(List.of(), from(FilterStep::commands))
			;
		// @formatter:on
	}

	@Test
	public void invalidCurve() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");

		// WHEN
		SimulationResult result = engine
				.simulate(request(
						located(cmd, "pdc0", "6000", "inverterEfficiency", "0.97",
								"inverterEfficiencyCurveValue", "10=96, 50=0.98"),
						WEATHER_DATUM, null, cmd));

		// THEN
		// @formatter:off
		then(result.messages())
			.as("The filter logs the invalid curve when the setting is applied")
			.singleElement()
			.returns(SimulationMessage.CODE_FILTER_LOG, from(SimulationMessage::code))
			.extracting(SimulationMessage::message)
			.asString()
			.contains("Ignoring invalid inverter efficiency curve")
			;
		then(pvStep(result).commands())
			.as("The command ran without the curve")
			.singleElement()
			.extracting(CommandInfo::command, list(String.class))
			.containsSubsequence("--inverter-efficiency", "0.97")
			.doesNotContain("--inverter-efficiency-curve")
			;
		// @formatter:on
	}

	@Test
	public void commandNotAllowed() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");

		// WHEN
		SimulationResult result = engine
				.simulate(request(located(cmd, "pdc0", "6000"), WEATHER_DATUM, null));

		// THEN
		final FilterStep step = pvStep(result);
		// @formatter:off
		then(result.messages())
			.as("The command is reported when the filter is created")
			.singleElement()
			.returns(SimulationMessage.CODE_FILTER_PROBLEM, from(SimulationMessage::code))
			.returns("pv", from(SimulationMessage::filterId))
			.extracting(SimulationMessage::message)
			.asString()
			.contains(cmd, "not in the Allowed Commands list")
			;
		then(step)
			.as("The filter failed")
			.returns(Status.Error, from(FilterStep::status))
			;
		then(step.commands())
			.as("The command did not run")
			.singleElement()
			.returns(false, from(CommandInfo::ran))
			;
		// @formatter:on
	}

	@Test
	public void commandTimeoutLimited() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");

		// WHEN
		SimulationResult result = engine.simulate(request(
				located(cmd, "pdc0", "6000", "commandTimeoutSeconds", "0"), WEATHER_DATUM, null, cmd));

		// THEN
		// @formatter:off
		then(result.messages())
			.as("Waiting forever is limited, in the filter's limitation")
			.singleElement()
			.returns(SimulationMessage.CODE_FILTER_LIMITATION, from(SimulationMessage::code))
			.extracting(SimulationMessage::message)
			.asString()
			.contains("at most 60 seconds")
			;
		then(pvStep(result))
			.as("The command ran")
			.returns(Status.Changed, from(FilterStep::status))
			;
		// @formatter:on
	}

	@Test
	public void server() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");
		try (PvlibServerStub server = new PvlibServerStub("/pv-expected-power", 200, """
				{"p_ac":3900.5,"p_dc":4050,"pac0":5000,"clipping":false}""")) {

			// WHEN
			SimulationResult result = engine.simulate(request(
					located(cmd, "pdc0", "6000", "serverUrl", server.url(), "lossLowLightPercent", "3"),
					WEATHER_DATUM, null));

			// THEN
			final FilterStep step = pvStep(result);
			// @formatter:off
			then(result.messages())
				.as("No messages, not even for the command that is not allowed, which does not run")
				.isEmpty()
				;
			then(step.output().i())
				.as("Expected power from the server result")
				.containsEntry("watts_expected", new BigDecimal("3900.5"))
				;
			then(step.commands())
				.as("The server call is recorded in place of a command")
				.singleElement()
				.returns(server.url() + "pv-expected-power", from(CommandInfo::url))
				.extracting(CommandInfo::command, list(String.class))
				.as("The options posted, as command arguments")
				.containsSubsequence("--pdc0", "6000")
				.containsSubsequence("--loss-low-light-percent", "3")
				;
			then(server.requests())
				.as("The filter posted its options once")
				.singleElement()
				.returns("/pv-expected-power", from(PvlibServerStub.Request::path))
				.extracting(r -> JSON.readTree(r.body()).path("loss-low-light-percent").asString())
				.as("The options without their leading dashes")
				.isEqualTo("3")
				;
			// @formatter:on
		}
	}

	@Test
	public void serverNotRunning() throws IOException {
		// GIVEN
		final String cmd = script("pv-expected-power.sh");

		// WHEN
		SimulationResult result = engine
				.simulate(request(located(cmd, "pdc0", "6000", "serverUrl", "http://127.0.0.1:1"),
						WEATHER_DATUM, null, cmd));

		// THEN
		// @formatter:off
		then(pvStep(result))
			.as("Like on a node, the datum is unchanged, and the command does not run")
			.returns(Status.Unchanged, from(FilterStep::status))
			.extracting(FilterStep::commands, list(CommandInfo.class))
			.singleElement()
			.returns("http://127.0.0.1:1/pv-expected-power", from(CommandInfo::url))
			.extracting(CommandInfo::error)
			.asString()
			.contains("cannot connect")
			;
		then(result.messages())
			.as("The filter's logged error is reported")
			.extracting(SimulationMessage::code)
			.containsExactly(SimulationMessage.CODE_FILTER_LOG)
			;
		// @formatter:on
	}

}
